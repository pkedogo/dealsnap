package com.dealsnap.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Represents a single deal returned by the AI and sent to the frontend.
 *
 * @JsonIgnoreProperties(ignoreUnknown = true)
 *   If Claude adds extra fields to its JSON that we haven't mapped here,
 *   Jackson ignores them instead of throwing an error. Defensive and safe.
 *
 * The field names here deliberately match the keys Claude is instructed
 * to return in its JSON — this is the contract between our prompt and
 * this class. If you rename a field here, update the prompt in DealService too.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class DealResult {

    private String name;         // Specific product name, e.g. "Sony WH-1000XM5 Wireless Headphones"
    private String store;        // Store name, e.g. "Best Buy"
    private String type;         // "store" (physical) or "online"
    private String storeColor;   // Hex color for the store dot in the UI, e.g. "#0046BE"
    private String description;  // Short description, e.g. "Open-box, 90-day warranty"
    private double priceNow;     // Current discounted price
    private double priceWas;     // Original price before discount
    private int discountPct;     // Discount percentage, e.g. 35
    private String distance;     // "1.2 mi" for stores, "Online" for web shops
    private String expiry;       // When the deal ends, e.g. "Today", "3 days"
    private boolean inStock;     // Whether the item is available
    private String rating;       // Star rating string, e.g. "4.5"

    // ── Constructor ────────────────────────────────────

    public DealResult() {
        // Required by Jackson for deserialization from Claude's JSON response
    }

    // ── Getters & Setters ──────────────────────────────

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getStore() { return store; }
    public void setStore(String store) { this.store = store; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getStoreColor() { return storeColor; }
    public void setStoreColor(String storeColor) { this.storeColor = storeColor; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public double getPriceNow() { return priceNow; }
    public void setPriceNow(double priceNow) { this.priceNow = priceNow; }

    public double getPriceWas() { return priceWas; }
    public void setPriceWas(double priceWas) { this.priceWas = priceWas; }

    public int getDiscountPct() { return discountPct; }
    public void setDiscountPct(int discountPct) { this.discountPct = discountPct; }

    public String getDistance() { return distance; }
    public void setDistance(String distance) { this.distance = distance; }

    public String getExpiry() { return expiry; }
    public void setExpiry(String expiry) { this.expiry = expiry; }

    public boolean isInStock() { return inStock; }
    public void setInStock(boolean inStock) { this.inStock = inStock; }

    public String getRating() { return rating; }
    public void setRating(String rating) { this.rating = rating; }
}