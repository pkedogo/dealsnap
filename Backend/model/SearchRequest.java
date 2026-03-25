package com.dealsnap.model;

/**
 * Represents a search request coming from the frontend.
 *
 * Jackson (our JSON library) automatically maps the JSON body:
 *   { "query": "Sony headphones", "location": "Warwick, RI", "imageBase64": null }
 * ...to this object when the controller receives a POST request.
 *
 * Why separate request/response models instead of Maps?
 * - Type safety: the compiler tells us if we misspell a field name
 * - Documentation: the class itself documents the API contract
 * - Validation: we can add @NotBlank etc. later without changing logic
 */
public class SearchRequest {

    /**
     * The item the user typed in, e.g. "iPhone 15 Pro".
     * Null when imageBase64 is provided (image mode).
     */
    private String query;

    /**
     * User's location string, e.g. "Warwick, RI".
     * Used to find nearby stores and phrase the AI prompt geographically.
     */
    private String location;

    /**
     * Base64-encoded image data, sent when the user uploads a photo.
     * Null when query is provided (text mode).
     * We keep it as a String here; AnthropicClient encodes it into the
     * vision message format that Claude expects.
     */
    private String imageBase64;

    // ── Constructors ───────────────────────────────────

    public SearchRequest() {
        // Required by Jackson for deserialization
    }

    public SearchRequest(String query, String location, String imageBase64) {
        this.query = query;
        this.location = location;
        this.imageBase64 = imageBase64;
    }

    // ── Getters & Setters ──────────────────────────────
    // Jackson needs setters to populate fields from JSON.

    public String getQuery() { return query; }
    public void setQuery(String query) { this.query = query; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getImageBase64() { return imageBase64; }
    public void setImageBase64(String imageBase64) { this.imageBase64 = imageBase64; }

    // ── Helpers ────────────────────────────────────────

    /** True when this is an image analysis request rather than a text search. */
    public boolean isImageSearch() {
        return imageBase64 != null && !imageBase64.isBlank();
    }
}