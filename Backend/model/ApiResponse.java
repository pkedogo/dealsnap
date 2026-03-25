package com.dealsnap.model;

import java.util.List;

/**
 * The full response sent back to the frontend as JSON.
 *
 * Why wrap deals in a response object instead of returning a raw list?
 * - We can add metadata without breaking the frontend (add a field, not change the root type)
 * - We can include error messages, AI analysis info, and status in one object
 * - It's a standard REST API convention
 *
 * The frontend receives this as:
 * {
 *   "success": true,
 *   "deals": [...],
 *   "aiTitle": "Sony WH-1000XM5 Headphones",
 *   "aiDescription": "Premium noise-cancelling over-ear headphones...",
 *   "aiTags": ["Sony", "Wireless", "Noise Cancelling"],
 *   "query": "headphones",
 *   "errorMessage": null
 * }
 */
public class ApiResponse {

    private boolean success;
    private List<DealResult> deals;

    // Populated only for image analysis requests
    private String aiTitle;
    private String aiDescription;
    private List<String> aiTags;

    private String query;         // The search term used (echoed back for UI display)
    private String errorMessage;  // Non-null only when success=false

    // ── Static factory methods ─────────────────────────
    // These make construction readable at the call site.

    public static ApiResponse ok(List<DealResult> deals, String query) {
        ApiResponse r = new ApiResponse();
        r.success = true;
        r.deals = deals;
        r.query = query;
        return r;
    }

    public static ApiResponse okWithAnalysis(List<DealResult> deals, String query,
                                              String aiTitle, String aiDescription,
                                              List<String> aiTags) {
        ApiResponse r = ok(deals, query);
        r.aiTitle = aiTitle;
        r.aiDescription = aiDescription;
        r.aiTags = aiTags;
        return r;
    }

    public static ApiResponse error(String message) {
        ApiResponse r = new ApiResponse();
        r.success = false;
        r.errorMessage = message;
        return r;
    }

    // ── Getters & Setters ──────────────────────────────

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public List<DealResult> getDeals() { return deals; }
    public void setDeals(List<DealResult> deals) { this.deals = deals; }

    public String getAiTitle() { return aiTitle; }
    public void setAiTitle(String aiTitle) { this.aiTitle = aiTitle; }

    public String getAiDescription() { return aiDescription; }
    public void setAiDescription(String aiDescription) { this.aiDescription = aiDescription; }

    public List<String> getAiTags() { return aiTags; }
    public void setAiTags(List<String> aiTags) { this.aiTags = aiTags; }

    public String getQuery() { return query; }
    public void setQuery(String query) { this.query = query; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
}