package com.fitsphere.model;

/**
 * A member's booking for a class (table: bookings).
 */
public class Booking {

    private Long id;
    private Long userId;
    /** Joined from users.full_name. */
    private String userName;
    private Long classId;
    /** Joined from gym_classes.name. */
    private String className;
    /** Joined from trainers.full_name. */
    private String trainerName;
    private String classDate;
    private String startTime;
    private String endTime;
    /** ISO-8601 timestamp. */
    private String bookingDate;
    /** BOOKED or CANCELLED. */
    private String status;
    /** Computed: the class start date/time has passed. */
    private boolean classStarted;

    public Booking() {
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

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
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

    public String getBookingDate() {
        return bookingDate;
    }

    public void setBookingDate(String bookingDate) {
        this.bookingDate = bookingDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isClassStarted() {
        return classStarted;
    }

    public void setClassStarted(boolean classStarted) {
        this.classStarted = classStarted;
    }
}
