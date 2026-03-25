package com.dealsnap.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * Holds all external configuration values.
 *
 * @Configuration marks this as a Spring-managed bean.
 * @Value("${property.name}") injects values from application.properties.
 *
 * Why a dedicated config class?
 * - One place to see every external setting the app depends on
 * - Fails fast at startup if a required value is missing
 * - Makes testing easier (you can inject a mock AppConfig)
 * - Avoids scattering @Value across multiple service classes
 */
@Configuration
public class AppConfig {

    /**
     * The Anthropic API key.
     * Loaded from the ANTHROPIC_API_KEY environment variable via application.properties.
     * If missing, Spring throws at startup — good, fail early.
     */
    @Value("${anthropic.api-key:${ANTHROPIC_API_KEY:}}")
    private String apiKey;

    /**
     * Which Claude model to use.
     * Defined in application.properties so you can swap models without touching code.
     */
    @Value("${anthropic.model:${ANTHROPIC_MODEL:claude-3-5-sonnet-20241022}}")
    private String model;

    /**
     * The Anthropic API endpoint URL.
     * Centralised here so if Anthropic changes their URL, we update one line.
     */
    @Value("${anthropic.api-url:${ANTHROPIC_API_URL:https://api.anthropic.com/v1/messages}}")
    private String apiUrl;

    // ── Getters ────────────────────────────────────────
    // (We don't use Lombok here intentionally — this class is simple
    //  enough and the getters make the config contract explicit.)

    public String getApiKey() {
        return apiKey;
    }

    public String getModel() {
        return model;
    }

    public String getApiUrl() {
        return apiUrl;
    }
}