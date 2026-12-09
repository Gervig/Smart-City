package app.external.llm;

import app.exceptions.ApiException;
import app.utils.Utils;

public record LlmSettings(boolean enabled, String apiUrl, int batchSize,
                          int timeoutSeconds, boolean useRag)
{
    public static LlmSettings fromConfig()
    {
        return new LlmSettings(
                envBoolean("AI_ENABLED", false),
                value("LLM_API_URL", "http://localhost:8090"),
                envInt("LLM_BATCH_SIZE", 5, 1, 50),
                envInt("LLM_TIMEOUT_SECONDS", 900, 1, 3600),
                envBoolean("LLM_USE_RAG", true));
    }

    private static String value(String name, String defaultValue)
    {
        String env = System.getenv(name);
        if (env != null && !env.isBlank())
        {
            return env.trim();
        }
        try
        {
            return Utils.getPropertyValue(name, "config.properties");
        }
        catch (ApiException missing)
        {
            return defaultValue;
        }
    }

    private static boolean envBoolean(String name, boolean defaultValue)
    {
        String env = System.getenv(name);
        if (env == null || env.isBlank())
        {
            return defaultValue;
        }
        return Boolean.parseBoolean(env.trim());
    }

    private static int envInt(String name, int defaultValue, int minimum, int maximum)
    {
        String env = System.getenv(name);
        if (env == null || env.isBlank())
        {
            return defaultValue;
        }
        try
        {
            int value = Integer.parseInt(env.trim());
            return value < minimum || value > maximum ? defaultValue : value;
        }
        catch (NumberFormatException exception)
        {
            return defaultValue;
        }
    }
}
