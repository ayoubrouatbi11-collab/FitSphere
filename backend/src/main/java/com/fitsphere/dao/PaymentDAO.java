package com.fitsphere.dao;

import com.fitsphere.model.Payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data access for the {@code payments} table.
 *
 * <p>{@link #insert} is only ever called inside the member-creation and
 * subscription-renewal transactions; there is no standalone payment creation.</p>
 */
public class PaymentDAO {

    private static final String SELECT =
            "SELECT pm.id, pm.user_id, u.full_name AS user_name, pm.subscription_id, pm.amount, "
            + "DATE_FORMAT(pm.payment_date, '%Y-%m-%d') AS payment_date, pm.payment_status, "
            + "DATE_FORMAT(pm.created_at, '%Y-%m-%dT%H:%i:%s') AS created_at "
            + "FROM payments pm JOIN users u ON u.id = pm.user_id";

    private static Payment map(ResultSet rs) throws SQLException {
        Payment payment = new Payment();
        payment.setId(rs.getLong("id"));
        payment.setUserId(rs.getLong("user_id"));
        payment.setUserName(rs.getString("user_name"));
        payment.setSubscriptionId(rs.getLong("subscription_id"));
        payment.setAmount(rs.getBigDecimal("amount"));
        payment.setPaymentDate(rs.getString("payment_date"));
        payment.setPaymentStatus(rs.getString("payment_status"));
        payment.setCreatedAt(rs.getString("created_at"));
        return payment;
    }

    /** Every payment, most recent first. */
    public List<Payment> findAll(Connection connection) throws SQLException {
        String sql = SELECT + " ORDER BY pm.payment_date DESC, pm.id DESC";
        try (PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Payment> payments = new ArrayList<>();
            while (rs.next()) {
                payments.add(map(rs));
            }
            return payments;
        }
    }

    public Payment findById(Connection connection, long id) throws SQLException {
        return findOne(connection, SELECT + " WHERE pm.id = ?", id);
    }

    public Payment findBySubscriptionId(Connection connection, long subscriptionId) throws SQLException {
        return findOne(connection, SELECT + " WHERE pm.subscription_id = ?", subscriptionId);
    }

    private static Payment findOne(Connection connection, String sql, long id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** Inserts a PAID payment for a subscription and returns its id. The date is YYYY-MM-DD. */
    public long insert(Connection connection, long userId, long subscriptionId, BigDecimal amount,
                       String paymentDate) throws SQLException {
        String sql = "INSERT INTO payments (user_id, subscription_id, amount, payment_date, payment_status) "
                + "VALUES (?, ?, ?, ?, 'PAID')";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, subscriptionId);
            ps.setBigDecimal(3, amount);
            ps.setString(4, paymentDate);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }
}
