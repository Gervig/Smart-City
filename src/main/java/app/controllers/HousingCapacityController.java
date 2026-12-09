package app.controllers;

import app.external.llm.LlmSettings;
import app.services.HousingCapacityEnrichmentReport;
import app.services.HousingCapacityEnrichmentService;
import io.javalin.http.Context;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiResponse;
import io.javalin.openapi.OpenApiSecurity;

import java.util.Map;

public class HousingCapacityController
{
    private final HousingCapacityEnrichmentService service;
    private final LlmSettings settings;

    public HousingCapacityController(HousingCapacityEnrichmentService service, LlmSettings settings)
    {
        this.service = service;
        this.settings = settings;
    }

    @OpenApi(path = "/api/admin/ai/housing-capacity", methods = HttpMethod.POST,
            operationId = "enrichHousingCapacity",
            summary = "Estimate apartment housing capacity with an external AI service",
            tags = "Administration",
            description = "Requires ADMIN. Calls an external AI service, overwrites housing.capacity,"
                    + " and can take several minutes per call. The feature is disabled unless AI_ENABLED=true.",
            security = @OpenApiSecurity(name = "BearerAuth"),
            queryParams = {
                    @OpenApiParam(name = "limit", type = Integer.class,
                            description = "Maximum housings to process, from 1 to 200; defaults to 10."),
                    @OpenApiParam(name = "afterId", type = Long.class,
                            description = "Start after this housing id; defaults to 0."),
                    @OpenApiParam(name = "useRag", type = Boolean.class,
                            description = "Override RAG usage; defaults to LLM_USE_RAG.")
            },
            responses = {
                    @OpenApiResponse(status = "200", description = "Housing capacity enrichment report.",
                            content = @OpenApiContent(from = HousingCapacityEnrichmentReport.class)),
                    @OpenApiResponse(status = "400", description = "Invalid query parameter."),
                    @OpenApiResponse(status = "401", description = "Missing or invalid bearer token."),
                    @OpenApiResponse(status = "403", description = "The authenticated user is not an ADMIN."),
                    @OpenApiResponse(status = "502", description = "The external LLM service failed or timed out."),
                    @OpenApiResponse(status = "503", description = "AI enrichment is disabled.")
            })
    public void enrich(Context ctx)
    {
        if (!settings.enabled())
        {
            ctx.status(503).json(Map.of(
                    "error", "AI enrichment is disabled in this deployment",
                    "status", 503));
            return;
        }

        int limit = integer(ctx, "limit", 10);
        long afterId = longInteger(ctx, "afterId", 0L);
        boolean useRag = booleanValue(ctx, "useRag", settings.useRag());
        if (limit < 1 || limit > 200)
        {
            throw new IllegalArgumentException("limit must be between 1 and 200");
        }
        if (afterId < 0)
        {
            throw new IllegalArgumentException("afterId must not be negative");
        }

        HousingCapacityEnrichmentReport report = service.enrich(limit, afterId, useRag);
        if (report.error() != null)
        {
            ctx.status(502).json(report);
            return;
        }
        ctx.json(report);
    }

    private int integer(Context ctx, String name, int defaultValue)
    {
        String value = ctx.queryParam(name);
        if (value == null)
        {
            return defaultValue;
        }
        try
        {
            return Integer.parseInt(value);
        }
        catch (NumberFormatException exception)
        {
            throw new IllegalArgumentException(name + " must be an integer");
        }
    }

    private long longInteger(Context ctx, String name, long defaultValue)
    {
        String value = ctx.queryParam(name);
        if (value == null)
        {
            return defaultValue;
        }
        try
        {
            return Long.parseLong(value);
        }
        catch (NumberFormatException exception)
        {
            throw new IllegalArgumentException(name + " must be an integer");
        }
    }

    private boolean booleanValue(Context ctx, String name, boolean defaultValue)
    {
        String value = ctx.queryParam(name);
        if (value == null)
        {
            return defaultValue;
        }
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))
        {
            return Boolean.parseBoolean(value);
        }
        throw new IllegalArgumentException(name + " must be true or false");
    }
}
