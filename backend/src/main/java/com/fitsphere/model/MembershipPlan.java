package com.fitsphere.model;

import java.math.BigDecimal;

/**
 * A membership plan offered by the gym (table: membership_plans).
 */
public class MembershipPlan {

    private Long id;
    private String name;
    private int durationMonths;
    private BigDecimal price;
    private String description;
    /** Column is_active; exposed in JSON as isActive. */
    private boolean active;

    public MembershipPlan() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getDurationMonths() {
        return durationMonths;
    }

    public void setDurationMonths(int durationMonths) {
        this.durationMonths = durationMonths;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
