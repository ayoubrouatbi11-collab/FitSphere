package com.fitsphere.service;

import com.fitsphere.config.AppConfig;
import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.BookingDAO;
import com.fitsphere.dao.GymClassDAO;
import com.fitsphere.dao.MembershipPlanDAO;
import com.fitsphere.dao.SubscriptionDAO;
import com.fitsphere.dao.TrainerDAO;
import com.fitsphere.model.Booking;
import com.fitsphere.model.GymClass;
import com.fitsphere.model.MembershipPlan;
import com.fitsphere.model.Subscription;
import com.fitsphere.model.Trainer;
import com.fitsphere.model.User;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Loads verified FitSphere data scoped strictly to the authenticated member
 * and public gym catalog (plans, trainers, upcoming classes).
 *
 * <p>All database connections are closed before any external AI API request
 * is made.</p>
 */
public class AssistantContextService {

    private static final int MAX_BOOKINGS = 8;
    private static final int MAX_UPCOMING_CLASSES = 15;
    private static final DateTimeFormatter NOW_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");

    private final SubscriptionDAO subscriptionDAO;
    private final BookingDAO bookingDAO;
    private final GymClassDAO gymClassDAO;
    private final MembershipPlanDAO planDAO;
    private final TrainerDAO trainerDAO;

    public AssistantContextService() {
        this(new SubscriptionDAO(), new BookingDAO(), new GymClassDAO(),
                new MembershipPlanDAO(), new TrainerDAO());
    }

    AssistantContextService(SubscriptionDAO subscriptionDAO, BookingDAO bookingDAO,
                            GymClassDAO gymClassDAO, MembershipPlanDAO planDAO,
                            TrainerDAO trainerDAO) {
        this.subscriptionDAO = subscriptionDAO;
        this.bookingDAO = bookingDAO;
        this.gymClassDAO = gymClassDAO;
        this.planDAO = planDAO;
        this.trainerDAO = trainerDAO;
    }

    /**
     * Builds a read-only summary of verified FitSphere data for {@code member}.
     * Never queries or includes other members' personal data.
     */
    public String buildVerifiedContext(User member) throws SQLException {
        List<Subscription> subscriptions;
        List<Booking> bookings;
        List<GymClass> upcomingClasses;
        List<MembershipPlan> plans;
        List<Trainer> trainers;

        try (Connection connection = DatabaseConnection.getConnection()) {
            subscriptions = subscriptionDAO.findByUser(connection, member.getId());
            bookings = bookingDAO.findByUser(connection, member.getId());
            upcomingClasses = gymClassDAO.findAll(connection, "SCHEDULED", false);
            plans = planDAO.findAll(connection, false);
            trainers = trainerDAO.findAll(connection, false);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("VERIFIED FITSPHERE DATA (live database snapshot at ")
          .append(ZonedDateTime.now(AppConfig.gymZone()).format(NOW_FMT))
          .append("):\n");

        appendMemberSection(sb, member, subscriptions);
        appendBookingsSection(sb, bookings);
        appendClassesSection(sb, upcomingClasses);
        appendPlansSection(sb, plans);
        appendTrainersSection(sb, trainers);
        appendGymPoliciesSection(sb);
        return sb.toString();
    }

    private static void appendMemberSection(StringBuilder sb, User member, List<Subscription> subscriptions) {
        sb.append("\n[Authenticated Member]\n");
        sb.append("- Name: ").append(safe(member.getFullName())).append('\n');
        sb.append("- Account Status: ").append(safe(member.getAccountStatus())).append('\n');

        Subscription current = null;
        for (Subscription s : subscriptions) {
            if (s.isCurrentlyValid()) {
                current = s;
                break;
            }
        }
        if (current != null) {
            sb.append("- Current Active Subscription: ").append(safe(current.getPlanName()))
              .append(" (valid from ").append(current.getStartDate())
              .append(" to ").append(current.getEndDate()).append(", status: ")
              .append(current.getStatus()).append(")\n");
        } else if (!subscriptions.isEmpty()) {
            Subscription latest = subscriptions.get(0);
            sb.append("- Current Active Subscription: NONE (not currently valid). Most recent subscription: ")
              .append(safe(latest.getPlanName())).append(" (").append(latest.getStartDate())
              .append(" to ").append(latest.getEndDate()).append(", status: ")
              .append(latest.getStatus()).append(")\n");
        } else {
            sb.append("- Current Active Subscription: NONE\n");
        }
    }

    private static void appendBookingsSection(StringBuilder sb, List<Booking> bookings) {
        sb.append("\n[Member's Personal Bookings (up to ").append(MAX_BOOKINGS).append(" most recent)]\n");
        if (bookings.isEmpty()) {
            sb.append("- None recorded.\n");
            return;
        }
        int limit = Math.min(bookings.size(), MAX_BOOKINGS);
        for (int i = 0; i < limit; i++) {
            Booking b = bookings.get(i);
            sb.append("- ").append(safe(b.getClassName()))
              .append(" with ").append(safe(b.getTrainerName()))
              .append(" on ").append(b.getClassDate())
              .append(" ").append(shortTime(b.getStartTime())).append("-").append(shortTime(b.getEndTime()))
              .append(" | status: ").append(b.getStatus())
              .append(b.isClassStarted() ? " (already started/past)" : " (upcoming)")
              .append('\n');
        }
    }

    private static void appendClassesSection(StringBuilder sb, List<GymClass> classes) {
        sb.append("\n[Upcoming Scheduled Gym Classes (up to ").append(MAX_UPCOMING_CLASSES).append(")]\n");
        if (classes.isEmpty()) {
            sb.append("- No upcoming scheduled classes right now.\n");
            return;
        }
        int limit = Math.min(classes.size(), MAX_UPCOMING_CLASSES);
        for (int i = 0; i < limit; i++) {
            GymClass c = classes.get(i);
            int remaining = Math.max(0, c.getCapacity() - c.getActiveBookingsCount());
            sb.append("- ").append(safe(c.getName()))
              .append(" | Trainer: ").append(safe(c.getTrainerName()))
              .append(" | Date: ").append(c.getClassDate())
              .append(" ").append(shortTime(c.getStartTime())).append("-").append(shortTime(c.getEndTime()))
              .append(" | Seats remaining: ").append(remaining).append("/").append(c.getCapacity())
              .append(c.isBookable() ? " | Bookable" : " | Not bookable");
            if (c.getDescription() != null && !c.getDescription().isBlank()) {
                sb.append(" | Notes: ").append(c.getDescription().trim());
            }
            sb.append('\n');
        }
    }

    private static void appendPlansSection(StringBuilder sb, List<MembershipPlan> plans) {
        sb.append("\n[Active Membership Plans]\n");
        if (plans.isEmpty()) {
            sb.append("- No active plans listed.\n");
            return;
        }
        for (MembershipPlan p : plans) {
            sb.append("- ").append(safe(p.getName()))
              .append(": ").append(p.getDurationMonths()).append(p.getDurationMonths() == 1 ? " month" : " months")
              .append(", ").append(p.getPrice()).append(" TND");
            if (p.getDescription() != null && !p.getDescription().isBlank()) {
                sb.append(" — ").append(p.getDescription().trim());
            }
            sb.append('\n');
        }
    }

    private static void appendTrainersSection(StringBuilder sb, List<Trainer> trainers) {
        sb.append("\n[Active Trainers]\n");
        if (trainers.isEmpty()) {
            sb.append("- No active trainers listed.\n");
            return;
        }
        for (Trainer t : trainers) {
            sb.append("- ").append(safe(t.getFullName()))
              .append(" (").append(safe(t.getSpecialization())).append(")\n");
        }
    }

    private static void appendGymPoliciesSection(StringBuilder sb) {
        sb.append("\n[FitSphere Platform Rules & Navigation]\n");
        sb.append("- Gym hours: Mon-Fri 06:30-22:00, Sat-Sun 09:00-18:00 (Sports Complex, Building C).\n");
        sb.append("- Subscriptions & Payments: FitSphere does NOT process online payments. New plans and renewals ")
          .append("are handled in person at the gym reception desk (cash or physical card terminal).\n");
        sb.append("- Booking eligibility: Requires a currently valid ACTIVE subscription, a SCHEDULED future class, ")
          .append("and available capacity. Members can cancel an active booking any time before the class starts.\n");
        sb.append("- Member Dashboard Pages:\n")
          .append("  * Dashboard (/member): Membership status overview and upcoming bookings.\n")
          .append("  * Classes (/member/classes): Browse upcoming scheduled classes, book seats, or cancel.\n")
          .append("  * My bookings (/member/bookings): View Upcoming and History tabs, cancel upcoming bookings.\n")
          .append("  * My subscription (/member/subscription): View current plan, end date, days left, and history.\n")
          .append("  * My profile (/member/profile): Edit full name and phone number, or change password ")
          .append("(email, role, and account status cannot be changed by members).\n");
    }

    private static String shortTime(String time) {
        if (time == null) {
            return "";
        }
        return time.length() >= 5 ? time.substring(0, 5) : time;
    }

    private static String safe(String value) {
        return value == null ? "N/A" : value.replace('\n', ' ').replace('\r', ' ').trim();
    }
}
