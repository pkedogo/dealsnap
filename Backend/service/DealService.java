package com.dealsnap.service;

import com.dealsnap.model.ApiResponse;
import com.dealsnap.model.DealResult;
import com.dealsnap.model.SearchRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Core business logic for the DealSnap application.
 *
 * This service sits between the HTTP layer (SearchController) and
 * the AI layer (AnthropicClient). It is responsible for:
 *
 *   1. Deciding which type of Claude prompt to send (text vs. vision)
 *   2. Writing the system prompts — the instructions that shape
 *      Claude's behaviour and tell it what JSON to output
 *   3. Cleaning Claude's response (stripping markdown code fences)
 *   4. Parsing the JSON response into DealResult objects
 *   5. Building the ApiResponse that the controller returns to the browser
 *
 * Why keep prompts in this file instead of a properties file?
 * Prompts are tightly coupled to the response parsing logic. If you
 * change a field name in the prompt, you must update the parser.
 * Keeping them together makes that coupling explicit and easy to maintain.
 *
 * @Service registers this with Spring's DI container so it can be
 * injected wherever needed (currently just SearchController).
 */
@Service
public class DealService {

    private static final Logger log = LoggerFactory.getLogger(DealService.class);

    private final AnthropicClient anthropicClient;
    private final ObjectMapper mapper;

    public DealService(AnthropicClient anthropicClient, ObjectMapper mapper) {
        this.anthropicClient = anthropicClient;
        this.mapper = mapper;
    }

    // ─────────────────────────────────────────────────────────────
    // PUBLIC API
    // ─────────────────────────────────────────────────────────────

    /**
     * Entry point called by the controller for every search request.
     * Routes to text or image handling based on what the frontend sent.
     */
    public ApiResponse handleSearch(SearchRequest request) {
        try {
            if (request.isImageSearch()) {
                return handleImageSearch(request);
            } else {
                return handleTextSearch(request);
            }
        } catch (Exception e) {
            log.error("Search failed for query='{}': {}", request.getQuery(), e.getMessage(), e);
            return ApiResponse.error("Search failed: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────
    // TEXT SEARCH
    // ─────────────────────────────────────────────────────────────

    private ApiResponse handleTextSearch(SearchRequest request) throws Exception {
        log.info("Text search: query='{}' location='{}'", request.getQuery(), request.getLocation());

        String systemPrompt = buildTextSystemPrompt();
        String userMessage = String.format(
            "Find deals for: \"%s\" near %s",
            request.getQuery(),
            request.getLocation() != null ? request.getLocation() : "the user's location"
        );

        String rawResponse = anthropicClient.sendTextPrompt(systemPrompt, userMessage);
        log.debug("Claude raw response (text): {}", rawResponse);

        List<DealResult> deals = parseDealArray(rawResponse);
        return ApiResponse.ok(deals, request.getQuery());
    }

    // ─────────────────────────────────────────────────────────────
    // IMAGE SEARCH
    // ─────────────────────────────────────────────────────────────

    private ApiResponse handleImageSearch(SearchRequest request) throws Exception {
        log.info("Image search: location='{}'", request.getLocation());

        String systemPrompt = buildVisionSystemPrompt();
        String userMessage = String.format(
            "Analyze this product image and find deals near %s",
            request.getLocation() != null ? request.getLocation() : "the user's location"
        );

        // We assume JPEG from browser uploads. If you want to support PNG,
        // detect the header bytes from the base64 string.
        String rawResponse = anthropicClient.sendVisionPrompt(
            systemPrompt,
            userMessage,
            request.getImageBase64(),
            "image/jpeg"
        );

        log.debug("Claude raw response (vision): {}", rawResponse);

        return parseVisionResponse(rawResponse, request.getQuery());
    }

    // ─────────────────────────────────────────────────────────────
    // PROMPT BUILDERS
    // ─────────────────────────────────────────────────────────────

    /**
     * System prompt for text searches.
     *
     * The prompt instructs Claude to:
     * - Return ONLY a JSON array (no prose, no markdown fences)
     * - Use specific field names that match DealResult exactly
     * - Include a realistic mix of local stores and online shops
     * - Vary discount levels and expiry dates for realism
     */
    private String buildTextSystemPrompt() {
        return """
            You are DealSnap, an AI deal-finding assistant. Given a product query and location,
            generate a JSON array of 8 realistic deals from a mix of local stores and online retailers.

            CRITICAL: Return ONLY the raw JSON array. No explanation, no markdown, no code fences.
            Start your response with [ and end with ].

            Each deal object must have EXACTLY these fields with these exact names:
            {
              "name": "specific product name with brand and model",
              "store": "store name (e.g. Walmart, Amazon, Best Buy, Target, Costco)",
              "type": "store" or "online",
              "storeColor": "a hex color that matches the store brand",
              "description": "one short sentence about condition or offer",
              "priceNow": 99.99,
              "priceWas": 149.99,
              "discountPct": 33,
              "distance": "1.2 mi" for stores, "Online" for web shops,
              "expiry": "Today" or "2 days" or "This week" etc.,
              "inStock": true or false,
              "rating": "4.5"
            }

            Rules:
            - Mix at least 3 local/physical stores with 3 online shops
            - Use real store names and their actual brand colors
            - Vary discount levels: some 10-20%, some 30-50%, some above 50%
            - Make prices realistic for the product category
            - At least one deal should have expiry "Today" to create urgency
            """;
    }

    /**
     * System prompt for image/vision searches.
     *
     * The vision prompt is more complex: Claude first identifies the item,
     * then produces both an analysis block AND the deals array in one response.
     * We parse them separately from the returned JSON object.
     */
    private String buildVisionSystemPrompt() {
        return """
            You are DealSnap's vision AI. Analyze the product in the image, identify it precisely,
            and then find deals for it near the user's location.

            CRITICAL: Return ONLY a raw JSON object. No explanation, no markdown, no code fences.
            Start your response with { and end with }.

            Return this exact structure:
            {
              "identified": true,
              "title": "exact product name with brand",
              "description": "what you see in the image, 1-2 sentences",
              "tags": ["tag1", "tag2", "tag3", "tag4"],
              "searchQuery": "the term you'd search to find this product",
              "deals": [
                {
                  "name": "...",
                  "store": "...",
                  "type": "store" or "online",
                  "storeColor": "hex color",
                  "description": "...",
                  "priceNow": 0.0,
                  "priceWas": 0.0,
                  "discountPct": 0,
                  "distance": "...",
                  "expiry": "...",
                  "inStock": true,
                  "rating": "4.5"
                }
              ]
            }

            If you cannot identify a product in the image, return:
            { "identified": false, "title": "", "description": "No product found", "tags": [], "searchQuery": "", "deals": [] }

            Generate 8 deals in the deals array. Follow the same rules as text search.
            """;
    }

    // ─────────────────────────────────────────────────────────────
    // RESPONSE PARSERS
    // ─────────────────────────────────────────────────────────────

    /**
     * Parse a raw JSON array string from Claude into a list of DealResult objects.
     *
     * Claude occasionally wraps its output in ```json ... ``` markdown fences
     * even when instructed not to, so we strip those before parsing.
     */
    private List<DealResult> parseDealArray(String raw) {
        String cleaned = stripJsonFences(raw);
        try {
            return mapper.readValue(cleaned, new TypeReference<List<DealResult>>() {});
        } catch (Exception e) {
            log.error("Failed to parse deal array. Raw: {}", cleaned, e);
            return new ArrayList<>();
        }
    }

    /**
     * Parse Claude's vision response JSON object.
     * Extracts the analysis fields AND the nested deals array.
     */
    private ApiResponse parseVisionResponse(String raw, String fallbackQuery) {
        String cleaned = stripJsonFences(raw);
        try {
            JsonNode root = mapper.readTree(cleaned);

            boolean identified = root.path("identified").asBoolean(false);
            if (!identified) {
                return ApiResponse.error("Could not identify a product in the image.");
            }

            String title = root.path("title").asText("");
            String description = root.path("description").asText("");
            String searchQuery = root.path("searchQuery").asText(fallbackQuery);

            // Parse the tags array into a List<String>
            List<String> tags = new ArrayList<>();
            JsonNode tagsNode = root.path("tags");
            if (tagsNode.isArray()) {
                tagsNode.forEach(t -> tags.add(t.asText()));
            }

            // Parse the nested deals array
            List<DealResult> deals = new ArrayList<>();
            JsonNode dealsNode = root.path("deals");
            if (dealsNode.isArray()) {
                deals = mapper.convertValue(dealsNode,
                        new TypeReference<List<DealResult>>() {});
            }

            return ApiResponse.okWithAnalysis(deals, searchQuery, title, description, tags);

        } catch (Exception e) {
            log.error("Failed to parse vision response. Raw: {}", cleaned, e);
            return ApiResponse.error("Failed to parse AI response: " + e.getMessage());
        }
    }

    /**
     * Strip markdown code fences that Claude sometimes adds.
     * Handles: ```json ... ``` and ``` ... ```
     */
    private String stripJsonFences(String raw) {
        if (raw == null) return "[]";
        return raw.trim()
                  .replaceAll("(?s)^```(?:json)?\\s*", "")
                  .replaceAll("(?s)\\s*```$", "")
                  .trim();
    }
}