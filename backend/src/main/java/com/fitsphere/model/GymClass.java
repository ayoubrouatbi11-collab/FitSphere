package com.fitsphere.model;

/**
 * A scheduled gym class (table: gym_classes).
 */
public class GymClass {

    private Long id;
    private String name;
    private String description;
    private Long trainerId;
    /** Joined from trainers.full_name. */
    private String trainerName;
    /** YYYY-MM-DD. */
    private String classDate;
    /** HH:mm:ss. */
    private String startTime;
    /** HH:mm:ss. */
    private String endTime;
    private int capacity;
    /** Computed: number of BOOKED bookings. */
    private int activeBookingsCount;
    /** SCHEDULED, CANCELLED or COMPLETED. */
    private String status;
    /** Computed: SCHEDULED and start date/time still in the future. */
    private boolean bookable;
    private String createdAt;

    public GymClass() {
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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Long getTrainerId() {
        return trainerId;
    }

    public void setTrainerId(Long trainerId) {
        this.trainerId = trainerId;
    }

    public String getTrainerName() {
        return trainerName;
    }

    public void setTrainerName(String trainerName) {
        this.trainerName = trainerName;
    }

    public String getClassDate() {
        return classDate;
    }

    public void setClassDate(String classDate) {
        this.classDate = classDate;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public int getActiveBookingsCount() {
        return activeBookingsCount;
    }

    public void setActiveBookingsCount(int activeBookingsCount) {
        this.activeBookingsCount = activeBookingsCount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isBookable() {
        return bookable;
    }

    public void setBookable(boolean bookable) {
        this.bookable = bookable;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
