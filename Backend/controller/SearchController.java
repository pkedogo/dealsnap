package com.dealsnap.controller;

import com.dealsnap.model.ApiResponse;
import com.dealsnap.model.SearchRequest;
import com.dealsnap.service.DealService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST controller — the HTTP interface between the frontend and our backend.
 *
 * @RestController = @Controller + @ResponseBody.
 *   Every method return value is automatically serialized to JSON by Jackson.
 *   We never write response.getWriter().write(...) manually.
 *
 * @RequestMapping("/api") prefixes all routes in this class with /api.
 *   So searchDeals() handles POST /api/search, health() handles GET /api/health.
 *
 * @CrossOrigin("*") allows the frontend to call this from any origin.
 *   In production you'd restrict this to your actual domain.
 *   During local development it's convenient to leave it open.
 *
 * Controller rules we follow:
 *   - Controllers only receive requests and return responses
 *   - All logic belongs in the service layer (DealService)
 *   - Controller methods should be short — ideally just one service call
 */
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class SearchController {

    private static final Logger log = LoggerFactory.getLogger(SearchController.class);

    // Spring injects DealService here at startup (constructor injection is preferred
    // over @Autowired field injection because it makes dependencies explicit and
    // makes testing easier — you can pass a mock without a Spring context).
    private final DealService dealService;

    public SearchController(DealService dealService) {
        this.dealService = dealService;
    }

    // ─────────────────────────────────────────────────────────────
    // ENDPOINTS
    // ─────────────────────────────────────────────────────────────

    /**
     * Main search endpoint. Handles both text searches and image analyses.
     *
     * The frontend sends a JSON body like:
     *   { "query": "iPhone 15", "location": "Warwick, RI", "imageBase64": null }
     *   or
     *   { "query": null, "location": "Warwick, RI", "imageBase64": "/9j/4AAQ..." }
     *
     * @RequestBody automatically deserializes the JSON body into a SearchRequest object.
     * ResponseEntity lets us control the HTTP status code as well as the body.
     */
    @PostMapping("/search")
    public ResponseEntity<ApiResponse> searchDeals(@RequestBody SearchRequest request) {
        log.info("Search request received: query='{}' imageSearch={}",
                request.getQuery(), request.isImageSearch());

        // Basic validation — return 400 Bad Request if nothing was provided
        if (!request.isImageSearch() &&
                (request.getQuery() == null || request.getQuery().isBlank())) {
            return ResponseEntity
                    .badRequest()
                    .body(ApiResponse.error("Please provide a search query or an image."));
        }

        ApiResponse response = dealService.handleSearch(request);

        // If the service returned an error, send 500 Internal Server Error.
        // For successful responses, send 200 OK.
        if (!response.isSuccess()) {
            return ResponseEntity.internalServerError().body(response);
        }

        return ResponseEntity.ok(response);
    }

    /**
     * Health check endpoint.
     *
     * Used to verify the server is running before the frontend tries a real request.
     * Also useful for monitoring tools, Docker health checks, etc.
     *
     * Returns: { "status": "ok", "service": "DealSnap" }
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "ok",
                "service", "DealSnap"
        ));
    }
}