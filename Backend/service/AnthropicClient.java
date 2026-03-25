package com.dealsnap.service;

import com.dealsnap.config.AppConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Low-level HTTP client for the Anthropic Messages API.
 *
 * Responsibilities:
 *   - Build the JSON request body (text or vision)
 *   - Set required headers (x-api-key, anthropic-version, content-type)
 *   - Send the HTTP request using Java's built-in HttpClient (no extra library needed)
 *   - Return the raw response text from Claude
 *   - Log errors and throw meaningful exceptions
 *
 * This class knows nothing about "deals" or "discounts" — it just
 * sends a prompt and returns Claude's reply as a String.
 * DealService is responsible for crafting prompts and parsing the response.
 *
 * @Component makes Spring manage this as a singleton bean,
 * so it's created once and reused (HttpClient is thread-safe).
 */
@Component
public class AnthropicClient {

    private static final Logger log = LoggerFactory.getLogger(AnthropicClient.class);

    private final AppConfig config;
    private final ObjectMapper mapper;

    // Java's built-in HTTP client — available since Java 11, no extra dependency needed.
    // We set a 30-second timeout; Claude can take a few seconds for complex prompts.
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    // Spring injects AppConfig and ObjectMapper automatically (constructor injection)
    public AnthropicClient(AppConfig config, ObjectMapper mapper) {
        this.config = config;
        this.mapper = mapper;
    }

    /**
     * Send a text-only prompt to Claude and return the response text.
     *
     * @param systemPrompt Instructions telling Claude how to behave
     * @param userMessage  The actual user question/request
     * @return Claude's response as a raw String (we expect JSON from our prompts)
     */
    public String sendTextPrompt(String systemPrompt, String userMessage) throws Exception {
        // Build the request body as a Jackson JSON tree
        ObjectNode body = mapper.createObjectNode();
        body.put("model", config.getModel());
        body.put("max_tokens", 1500);
        body.put("system", systemPrompt);

        // messages is an array with one user message
        ArrayNode messages = body.putArray("messages");
        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);

        return sendRequest(body);
    }

    /**
     * Send a vision prompt (text + image) to Claude.
     * Used when the user uploads a photo for analysis.
     *
     * @param systemPrompt   Instructions for Claude
     * @param userText       Text accompanying the image
     * @param imageBase64    Base64-encoded image data (without the data:image/... prefix)
     * @param mediaType      Image MIME type, e.g. "image/jpeg" or "image/png"
     * @return Claude's response as a raw String
     */
    public String sendVisionPrompt(String systemPrompt, String userText,
                                    String imageBase64, String mediaType) throws Exception {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", config.getModel());
        body.put("max_tokens", 1500);
        body.put("system", systemPrompt);

        ArrayNode messages = body.putArray("messages");
        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");

        // Vision messages use a content array with two blocks:
        // 1. An image block (base64 encoded)
        // 2. A text block (the question)
        // This is the format Anthropic's API requires for multimodal input.
        ArrayNode content = userMsg.putArray("content");

        ObjectNode imageBlock = content.addObject();
        imageBlock.put("type", "image");
        ObjectNode source = imageBlock.putObject("source");
        source.put("type", "base64");
        source.put("media_type", mediaType);
        source.put("data", imageBase64);

        ObjectNode textBlock = content.addObject();
        textBlock.put("type", "text");
        textBlock.put("text", userText);

        return sendRequest(body);
    }

    /**
     * Shared HTTP sending logic used by both text and vision methods.
     * Builds the request, sends it, checks the status, extracts the text.
     */
    private String sendRequest(ObjectNode body) throws Exception {
        String requestJson = mapper.writeValueAsString(body);
        log.debug("Sending request to Anthropic: {} chars", requestJson.length());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(config.getApiUrl()))
                // Anthropic requires these three headers
                .header("Content-Type", "application/json")
                .header("x-api-key", config.getApiKey())
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                .timeout(Duration.ofSeconds(30))
                .build();

        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString());

        log.debug("Anthropic response status: {}", response.statusCode());

        if (response.statusCode() != 200) {
            log.error("Anthropic API error {}: {}", response.statusCode(), response.body());
            throw new RuntimeException("Anthropic API returned status " + response.statusCode()
                    + ": " + response.body());
        }

        // The response JSON looks like:
        // { "content": [ { "type": "text", "text": "..." } ], ... }
        // We extract just the text value.
        JsonNode responseJson = mapper.readTree(response.body());
        JsonNode contentArray = responseJson.get("content");

        if (contentArray == null || !contentArray.isArray() || contentArray.isEmpty()) {
            throw new RuntimeException("Unexpected Anthropic response format: " + response.body());
        }

        // Find the first text block (there could theoretically be multiple)
        for (JsonNode block : contentArray) {
            if ("text".equals(block.path("type").asText())) {
                return block.path("text").asText();
            }
        }

        throw new RuntimeException("No text block found in Anthropic response");
    }
}