package app.external.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Calls the local LLM API at POST {LLM_API_URL}/ai/ask.
 */
public class HttpHousingCapacityClient implements HousingCapacityClient {
    public static final String REQUEST_TYPE = "HOUSING_CAPACITY";
    public static final String DEFAULT_LLM_API_URL = "http://localhost:8090";
    public static final String DEFAULT_ENDPOINT_URL = DEFAULT_LLM_API_URL + "/ai/ask";
    // A small local model on a school laptop can be slow.
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(300);

    private final String endpointUrl;
    private final Duration timeout;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public HttpHousingCapacityClient() {
        this(DEFAULT_LLM_API_URL, DEFAULT_TIMEOUT);
    }

    public HttpHousingCapacityClient(String llmApiUrl, Duration timeout) {
        String base = llmApiUrl == null || llmApiUrl.isBlank()
                ? DEFAULT_LLM_API_URL : llmApiUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        this.endpointUrl = base.endsWith("/ai/ask") ? base : base + "/ai/ask";
        this.timeout = timeout == null ? DEFAULT_TIMEOUT : timeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public List<Estimate> estimate(List<HousingInput> buildings) {
        return estimate(buildings, true);
    }

    @Override
    public List<Estimate> estimate(List<HousingInput> buildings, boolean useRag) {
        String body;
        try {
            body = objectMapper.writeValueAsString(HousingCapacityContextBuilder.build(buildings, useRag));
        } catch (IOException exception) {
            throw new LlmException("Could not build LLM request", exception);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpointUrl))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new LlmException("LLM API returned HTTP " + response.statusCode(), response.statusCode());
            }
            return parseEstimates(response.body());
        } catch (HttpTimeoutException exception) {
            throw new LlmException("LLM request timed out", exception, 0, true);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new LlmException("LLM request was interrupted", exception);
        } catch (IOException exception) {
            throw new LlmException("LLM request failed", exception);
        }
    }

    private List<Estimate> parseEstimates(String apiBody) {
        try {
            JsonNode results = objectMapper.readTree(apiBody).path("results");
            if (!results.isArray()) {
                throw new LlmException("LLM answer has no results array");
            }
            List<Estimate> estimates = new ArrayList<>();
            for (JsonNode result : results) {
                String id = result.path("id").isTextual() ? result.path("id").asText() : null;
                if (id == null || id.isBlank()) {
                    continue;
                }
                JsonNode errorNode = result.get("error");
                String error = errorNode != null && !errorNode.isNull() ? errorNode.asText() : null;
                JsonNode capacityNode = result.get("capacity");
                Integer capacity = capacityNode != null && capacityNode.isIntegralNumber()
                        && capacityNode.intValue() >= 1 ? capacityNode.intValue() : null;
                JsonNode baselineNode = result.get("baselineCapacity");
                Integer baseline = baselineNode != null && baselineNode.isIntegralNumber()
                        ? baselineNode.intValue() : null;
                estimates.add(new Estimate(id, capacity,
                        result.path("confidence").asText("unknown"),
                        result.path("reasoning").asText(""),
                        baseline, error));
            }
            return List.copyOf(estimates);
        } catch (IOException exception) {
            throw new LlmException("LLM answer was not valid JSON", exception);
        }
    }
}
