package com.fitsphere.model;

/**
 * A member's subscription to a plan (table: subscriptions).
 */
public class Subscription {

    private Long id;
    private Long userId;
    /** Joined from users.full_name. */
    private String userName;
    private Long planId;
    /** Joined from membership_plans.name. */
    private String planName;
    /** YYYY-MM-DD. */
    private String startDate;
    /** YYYY-MM-DD. */
    private String endDate;
    /** ACTIVE, EXPIRED or CANCELLED (stored value). */
    private String status;
    /** Computed: status ACTIVE and today between start and end date. */
    private boolean currentlyValid;
    private String createdAt;

    public Subscription() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public Long getPlanId() {
        return planId;
    }

    public void setPlanId(Long planId) {
        this.planId = planId;
    }

    public String getPlanName() {
        return planName;
    }

    public void setPlanName(String planName) {
        this.planName = planName;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isCurrentlyValid() {
        return currentlyValid;
    }

    public void setCurrentlyValid(boolean currentlyValid) {
        this.currentlyValid = currentlyValid;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
