package com.fitsphere.dao;

import com.fitsphere.model.Trainer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Data access for the {@code trainers} table. */
public class TrainerDAO {

    private static final String COLUMNS = "id, full_name, specialization, phone, email, is_active";

    private static Trainer map(ResultSet rs) throws SQLException {
        Trainer trainer = new Trainer();
        trainer.setId(rs.getLong("id"));
        trainer.setFullName(rs.getString("full_name"));
        trainer.setSpecialization(rs.getString("specialization"));
        trainer.setPhone(rs.getString("phone"));
        trainer.setEmail(rs.getString("email"));
        trainer.setActive(rs.getBoolean("is_active"));
        return trainer;
    }

    /** Lists trainers by name. Inactive trainers are included only when requested. */
    public List<Trainer> findAll(Connection connection, boolean includeInactive) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM trainers"
                + (includeInactive ? "" : " WHERE is_active = TRUE") + " ORDER BY full_name, id";
        try (PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Trainer> trainers = new ArrayList<>();
            while (rs.next()) {
                trainers.add(map(rs));
            }
            return trainers;
        }
    }

    public Trainer findById(Connection connection, long id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM trainers WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public boolean emailExists(Connection connection, String email, long excludeId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM trainers WHERE email = ? AND id <> ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setLong(2, excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    public long insert(Connection connection, String fullName, String specialization, String phone,
                       String email) throws SQLException {
        String sql = "INSERT INTO trainers (full_name, specialization, phone, email, is_active) "
                + "VALUES (?, ?, ?, ?, TRUE)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, fullName);
            ps.setString(2, specialization);
            DaoSupport.setNullableString(ps, 3, phone);
            DaoSupport.setNullableString(ps, 4, email);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }

    public void update(Connection connection, long id, String fullName, String specialization, String phone,
                       String email) throws SQLException {
        String sql = "UPDATE trainers SET full_name = ?, specialization = ?, phone = ?, email = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, specialization);
            DaoSupport.setNullableString(ps, 3, phone);
            DaoSupport.setNullableString(ps, 4, email);
            ps.setLong(5, id);
            ps.executeUpdate();
        }
    }

    /** Sets is_active (soft delete = FALSE). Returns false when the trainer does not exist. */
    public boolean setActive(Connection connection, long id, boolean active) throws SQLException {
        String sql = "UPDATE trainers SET is_active = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        }
    }
}
