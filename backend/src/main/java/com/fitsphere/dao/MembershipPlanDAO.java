package com.fitsphere.dao;

import com.fitsphere.model.MembershipPlan;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Data access for the {@code membership_plans} table. */
public class MembershipPlanDAO {

    private static final String COLUMNS = "id, name, duration_months, price, description, is_active";

    private static MembershipPlan map(ResultSet rs) throws SQLException {
        MembershipPlan plan = new MembershipPlan();
        plan.setId(rs.getLong("id"));
        plan.setName(rs.getString("name"));
        plan.setDurationMonths(rs.getInt("duration_months"));
        plan.setPrice(rs.getBigDecimal("price"));
        plan.setDescription(rs.getString("description"));
        plan.setActive(rs.getBoolean("is_active"));
        return plan;
    }

    /** Lists plans by duration then price. Inactive plans are included only when requested. */
    public List<MembershipPlan> findAll(Connection connection, boolean includeInactive) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM membership_plans"
                + (includeInactive ? "" : " WHERE is_active = TRUE") + " ORDER BY duration_months, price, id";
        try (PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<MembershipPlan> plans = new ArrayList<>();
            while (rs.next()) {
                plans.add(map(rs));
            }
            return plans;
        }
    }

    public MembershipPlan findById(Connection connection, long id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM membership_plans WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public boolean nameExists(Connection connection, String name, long excludeId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM membership_plans WHERE name = ? AND id <> ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setLong(2, excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    public long insert(Connection connection, String name, int durationMonths, BigDecimal price,
                       String description) throws SQLException {
        String sql = "INSERT INTO membership_plans (name, duration_months, price, description, is_active) "
                + "VALUES (?, ?, ?, ?, TRUE)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setInt(2, durationMonths);
            ps.setBigDecimal(3, price);
            DaoSupport.setNullableString(ps, 4, description);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }

    public void update(Connection connection, long id, String name, int durationMonths, BigDecimal price,
                       String description) throws SQLException {
        String sql = "UPDATE membership_plans SET name = ?, duration_months = ?, price = ?, description = ? "
                + "WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, durationMonths);
            ps.setBigDecimal(3, price);
            DaoSupport.setNullableString(ps, 4, description);
            ps.setLong(5, id);
            ps.executeUpdate();
        }
    }

    /** Sets is_active (soft delete = FALSE). Returns false when the plan does not exist. */
    public boolean setActive(Connection connection, long id, boolean active) throws SQLException {
        String sql = "UPDATE membership_plans SET is_active = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        }
    }
}
