package app.external.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpHousingCapacityClientTest {
    private HttpServer server;
    private HttpHousingCapacityClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        client = new HttpHousingCapacityClient(
                "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(2));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private void handler(int status, String body) {
        server.createContext("/ai/ask", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private HousingCapacityClient.HousingInput input(String id) {
        return new HousingCapacityClient.HousingInput(id, 5, 30, 15.0, 630.0);
    }

    @Test
    @DisplayName("sends the real batch request and parses happy-path results")
    void happyPath() throws IOException {
        server.createContext("/ai/ask", exchange -> {
            JsonNode request = mapper.readTree(exchange.getRequestBody());
            assertEquals("HOUSING_CAPACITY", request.path("requestType").asText());
            assertTrue(request.path("useRag").asBoolean());
            assertEquals("way/123", request.path("buildings").get(0).path("id").asText());
            String response = "{\"results\":[{\"id\":\"way/123\",\"tier\":\"B\",\"situation\":\"ok\","
                    + "\"capacity\":63,\"modelCapacity\":63,\"confidence\":\"medium\",\"reasoning\":\"estimated\","
                    + "\"cappedByCeiling\":false,\"ceiling\":126,\"baselineCapacity\":63,"
                    + "\"baselineBasis\":\"flats\",\"ragUsed\":true,\"error\":null}]}";
            exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
            exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });

        List<HousingCapacityClient.Estimate> estimates = client.estimate(List.of(input("way/123")));

        assertEquals(1, estimates.size());
        HousingCapacityClient.Estimate estimate = estimates.get(0);
        assertEquals("way/123", estimate.id());
        assertEquals(63, estimate.capacity());
        assertEquals(63, estimate.baselineCapacity());
        assertEquals("medium", estimate.confidence());
        assertEquals("estimated", estimate.reasoning());
        assertNull(estimate.error());
    }

    @Test
    @DisplayName("omits unknown fields and out-of-range values")
    void unknownAndOutOfRangeFieldsOmitted() throws IOException {
        server.createContext("/ai/ask", exchange -> {
            JsonNode building = mapper.readTree(exchange.getRequestBody()).path("buildings").get(0);
            assertFalse(building.has("numberOfLevels"));
            assertFalse(building.has("numberOfFlats"));
            assertFalse(building.has("heightMeters"));
            assertFalse(building.has("footprintM2"));
            String response = "{\"results\":[]}";
            exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
            exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });

        HousingCapacityClient.HousingInput unknown = new HousingCapacityClient.HousingInput(
                "node/1", null, null, null, null);
        assertTrue(client.estimate(List.of(unknown)).isEmpty());

        server.removeContext("/ai/ask");
        server.createContext("/ai/ask", exchange -> {
            JsonNode building = mapper.readTree(exchange.getRequestBody()).path("buildings").get(0);
            assertFalse(building.has("numberOfLevels"));
            assertFalse(building.has("numberOfFlats"));
            assertFalse(building.has("heightMeters"));
            assertFalse(building.has("footprintM2"));
            String response = "{\"results\":[]}";
            exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
            exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        HousingCapacityClient.HousingInput outOfRange = new HousingCapacityClient.HousingInput(
                "node/2", 61, 501, 201.0, 20001.0);
        assertTrue(client.estimate(List.of(outOfRange)).isEmpty());
    }

    @Test
    @DisplayName("returns per-building errors with null capacity")
    void perBuildingError() {
        handler(200, "{\"results\":[{\"id\":\"way/123\",\"capacity\":null,"
                + "\"confidence\":\"low\",\"reasoning\":\"\",\"baselineCapacity\":63,"
                + "\"error\":\"model failed\"}]}");

        List<HousingCapacityClient.Estimate> estimates = client.estimate(List.of(input("way/123")));

        assertEquals(1, estimates.size());
        assertNull(estimates.get(0).capacity());
        assertEquals("model failed", estimates.get(0).error());
    }

    @Test
    @DisplayName("turns HTTP 500 into LlmException")
    void http500() {
        handler(500, "failure");

        LlmException exception = assertThrows(LlmException.class,
                () -> client.estimate(List.of(input("way/123"))));

        assertEquals(500, exception.getStatusCode());
    }

    @Test
    @DisplayName("turns HTTP timeout into LlmException")
    void timeout() throws IOException {
        HttpHousingCapacityClient shortClient = new HttpHousingCapacityClient(
                "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMillis(50));
        server.createContext("/ai/ask", exchange -> {
            try {
                Thread.sleep(250);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        LlmException exception = assertThrows(LlmException.class,
                () -> shortClient.estimate(List.of(input("way/123"))));

        assertTrue(exception.isTimeout());
    }
}
