package com.fitsphere.dao;

import com.fitsphere.model.Subscription;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data access for the {@code subscriptions} table.
 *
 * <p>Validity is never stored: {@code is_currently_valid} is computed in every
 * query as {@code status = 'ACTIVE' AND CURRENT_DATE BETWEEN start_date AND end_date}.</p>
 */
public class SubscriptionDAO {

    private static final String SELECT =
            "SELECT s.id, s.user_id, u.full_name AS user_name, s.plan_id, p.name AS plan_name, "
            + "DATE_FORMAT(s.start_date, '%Y-%m-%d') AS start_date, "
            + "DATE_FORMAT(s.end_date, '%Y-%m-%d') AS end_date, s.status, "
            + "(s.status = 'ACTIVE' AND CURRENT_DATE BETWEEN s.start_date AND s.end_date) AS is_currently_valid, "
            + "DATE_FORMAT(s.created_at, '%Y-%m-%dT%H:%i:%s') AS created_at "
            + "FROM subscriptions s "
            + "JOIN users u ON u.id = s.user_id "
            + "JOIN membership_plans p ON p.id = s.plan_id";

    private static Subscription map(ResultSet rs) throws SQLException {
        Subscription s = new Subscription();
        s.setId(rs.getLong("id"));
        s.setUserId(rs.getLong("user_id"));
        s.setUserName(rs.getString("user_name"));
        s.setPlanId(rs.getLong("plan_id"));
        s.setPlanName(rs.getString("plan_name"));
        s.setStartDate(rs.getString("start_date"));
        s.setEndDate(rs.getString("end_date"));
        s.setStatus(rs.getString("status"));
        s.setCurrentlyValid(rs.getBoolean("is_currently_valid"));
        s.setCreatedAt(rs.getString("created_at"));
        return s;
    }

    private static List<Subscription> list(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            List<Subscription> subscriptions = new ArrayList<>();
            while (rs.next()) {
                subscriptions.add(map(rs));
            }
            return subscriptions;
        }
    }

    /** Every subscription, newest first. */
    public List<Subscription> findAll(Connection connection) throws SQLException {
        String sql = SELECT + " ORDER BY s.created_at DESC, s.id DESC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            return list(ps);
        }
    }

    /** A member's complete subscription history, most recent start date first. */
    public List<Subscription> findByUser(Connection connection, long userId) throws SQLException {
        String sql = SELECT + " WHERE s.user_id = ? ORDER BY s.start_date DESC, s.id DESC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            return list(ps);
        }
    }

    public Subscription findById(Connection connection, long id) throws SQLException {
        String sql = SELECT + " WHERE s.id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** Dynamic validity check used by the booking transaction. */
    public boolean hasValidSubscription(Connection connection, long userId) throws SQLException {
        String sql = "SELECT id FROM subscriptions "
                + "WHERE user_id = ? AND status = 'ACTIVE' AND CURRENT_DATE BETWEEN start_date AND end_date "
                + "LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Inserts an ACTIVE subscription and returns its id. Dates are YYYY-MM-DD. */
    public long insert(Connection connection, long userId, long planId, String startDate, String endDate)
            throws SQLException {
        String sql = "INSERT INTO subscriptions (user_id, plan_id, start_date, end_date, status) "
                + "VALUES (?, ?, ?, ?, 'ACTIVE')";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, planId);
            ps.setString(3, startDate);
            ps.setString(4, endDate);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }

    /** Sets the stored status. Returns false when the subscription does not exist. */
    public boolean updateStatus(Connection connection, long id, String status) throws SQLException {
        String sql = "UPDATE subscriptions SET status = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        }
    }
}
