package com.fitsphere.util;

import com.fitsphere.model.Booking;
import com.fitsphere.model.GymClass;
import com.fitsphere.model.MembershipPlan;
import com.fitsphere.model.Payment;
import com.fitsphere.model.Subscription;
import com.fitsphere.model.Trainer;
import com.fitsphere.model.User;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Builds the JSON shapes defined in docs/API_CONTRACT.md from model objects.
 * Each method lists exactly the keys of the corresponding contract example, so
 * nothing else (in particular no password hash) can leak into a response.
 */
public final class ResponseMapper {

    private ResponseMapper() {
    }

    public static <T> List<Map<String, Object>> list(List<T> items, Function<T, Map<String, Object>> mapper) {
        List<Map<String, Object>> out = new ArrayList<>(items.size());
        for (T item : items) {
            out.add(mapper.apply(item));
        }
        return out;
    }

    /** The 6-field user object (login, /auth/me, profile). */
    public static Map<String, Object> user(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("fullName", u.getFullName());
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("role", u.getRole());
        m.put("accountStatus", u.getAccountStatus());
        return m;
    }

    /** The administrative user object: the 6 fields plus createdAt. */
    public static Map<String, Object> userWithCreatedAt(User u) {
        Map<String, Object> m = user(u);
        m.put("createdAt", u.getCreatedAt());
        return m;
    }

    public static Map<String, Object> trainer(Trainer t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("fullName", t.getFullName());
        m.put("specialization", t.getSpecialization());
        m.put("phone", t.getPhone());
        m.put("email", t.getEmail());
        m.put("isActive", t.isActive());
        return m;
    }

    public static Map<String, Object> plan(MembershipPlan p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("durationMonths", p.getDurationMonths());
        m.put("price", p.getPrice());
        m.put("description", p.getDescription());
        m.put("isActive", p.isActive());
        return m;
    }

    /** Subscription as returned by GET /subscriptions/my (no member fields). */
    public static Map<String, Object> memberSubscription(Subscription s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("planId", s.getPlanId());
        m.put("planName", s.getPlanName());
        m.put("startDate", s.getStartDate());
        m.put("endDate", s.getEndDate());
        m.put("status", s.getStatus());
        m.put("isCurrentlyValid", s.isCurrentlyValid());
        m.put("createdAt", s.getCreatedAt());
        return m;
    }

    /** Subscription as returned by GET /subscriptions and GET /subscriptions/{id}. */
    public static Map<String, Object> subscription(Subscription s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("userId", s.getUserId());
        m.put("userName", s.getUserName());
        m.put("planId", s.getPlanId());
        m.put("planName", s.getPlanName());
        m.put("startDate", s.getStartDate());
        m.put("endDate", s.getEndDate());
        m.put("status", s.getStatus());
        m.put("isCurrentlyValid", s.isCurrentlyValid());
        m.put("createdAt", s.getCreatedAt());
        return m;
    }

    public static Map<String, Object> payment(Payment p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("userId", p.getUserId());
        m.put("userName", p.getUserName());
        m.put("subscriptionId", p.getSubscriptionId());
        m.put("amount", p.getAmount());
        m.put("paymentDate", p.getPaymentDate());
        m.put("paymentStatus", p.getPaymentStatus());
        m.put("createdAt", p.getCreatedAt());
        return m;
    }

    /** Payment block inside the member-creation and renewal responses. */
    public static Map<String, Object> paymentSummary(Payment p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("amount", p.getAmount());
        m.put("paymentDate", p.getPaymentDate());
        m.put("paymentStatus", p.getPaymentStatus());
        return m;
    }

    /** Class as returned by GET /classes and GET /classes/{id}. */
    public static Map<String, Object> gymClass(GymClass c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("description", c.getDescription());
        m.put("trainerId", c.getTrainerId());
        m.put("trainerName", c.getTrainerName());
        m.put("classDate", c.getClassDate());
        m.put("startTime", c.getStartTime());
        m.put("endTime", c.getEndTime());
        m.put("capacity", c.getCapacity());
        m.put("activeBookingsCount", c.getActiveBookingsCount());
        m.put("status", c.getStatus());
        m.put("isBookable", c.isBookable());
        return m;
    }

    /** Class block inside the create/update responses. */
    public static Map<String, Object> gymClassSummary(GymClass c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("trainerId", c.getTrainerId());
        m.put("classDate", c.getClassDate());
        m.put("startTime", c.getStartTime());
        m.put("endTime", c.getEndTime());
        m.put("capacity", c.getCapacity());
        m.put("status", c.getStatus());
        return m;
    }

    /** Booking as returned by GET /bookings/my. */
    public static Map<String, Object> memberBooking(Booking b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("classId", b.getClassId());
        m.put("className", b.getClassName());
        m.put("trainerName", b.getTrainerName());
        m.put("classDate", b.getClassDate());
        m.put("startTime", b.getStartTime());
        m.put("endTime", b.getEndTime());
        m.put("bookingDate", b.getBookingDate());
        m.put("status", b.getStatus());
        return m;
    }

    /** Booking as returned by GET /bookings (administrative oversight): adds the member. */
    public static Map<String, Object> booking(Booking b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("userId", b.getUserId());
        m.put("userName", b.getUserName());
        m.put("classId", b.getClassId());
        m.put("className", b.getClassName());
        m.put("trainerName", b.getTrainerName());
        m.put("classDate", b.getClassDate());
        m.put("startTime", b.getStartTime());
        m.put("endTime", b.getEndTime());
        m.put("bookingDate", b.getBookingDate());
        m.put("status", b.getStatus());
        return m;
    }
}
