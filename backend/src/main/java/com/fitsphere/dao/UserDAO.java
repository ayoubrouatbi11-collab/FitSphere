package com.fitsphere.dao;

import com.fitsphere.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Data access for the {@code users} table. */
public class UserDAO {

    private static final String COLUMNS =
            "id, full_name, email, password, phone, role, account_status, "
            + "DATE_FORMAT(created_at, '%Y-%m-%dT%H:%i:%s') AS created_at";

    private static User map(ResultSet rs) throws SQLException {
        User user = new User();
        user.setId(rs.getLong("id"));
        user.setFullName(rs.getString("full_name"));
        user.setEmail(rs.getString("email"));
        user.setPassword(rs.getString("password"));
        user.setPhone(rs.getString("phone"));
        user.setRole(rs.getString("role"));
        user.setAccountStatus(rs.getString("account_status"));
        user.setCreatedAt(rs.getString("created_at"));
        return user;
    }

    public User findById(Connection connection, long id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public User findByEmail(Connection connection, String email) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE email = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /**
     * Lists users, newest first.
     *
     * @param role   MEMBER or ADMIN, or null for every role
     * @param status ACTIVE or INACTIVE, or null for every status
     */
    public List<User> findAll(Connection connection, String role, String status) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM users WHERE 1 = 1");
        List<String> params = new ArrayList<>();
        if (role != null) {
            sql.append(" AND role = ?");
            params.add(role);
        }
        if (status != null) {
            sql.append(" AND account_status = ?");
            params.add(status);
        }
        sql.append(" ORDER BY created_at DESC, id DESC");
        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<User> users = new ArrayList<>();
                while (rs.next()) {
                    users.add(map(rs));
                }
                return users;
            }
        }
    }

    /** True when another user (id different from {@code excludeId}) already uses the email. */
    public boolean emailExists(Connection connection, String email, long excludeId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM users WHERE email = ? AND id <> ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setLong(2, excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    /** Inserts an active MEMBER account and returns its id. */
    public long insertMember(Connection connection, String fullName, String email, String passwordHash,
                             String phone) throws SQLException {
        String sql = "INSERT INTO users (full_name, email, password, phone, role, account_status) "
                + "VALUES (?, ?, ?, ?, 'MEMBER', 'ACTIVE')";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, fullName);
            ps.setString(2, email);
            ps.setString(3, passwordHash);
            ps.setString(4, phone);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }

    /** Member self-service update: only full name and phone. */
    public void updateProfile(Connection connection, long id, String fullName, String phone) throws SQLException {
        String sql = "UPDATE users SET full_name = ?, phone = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, phone);
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    /** Administrative update: full name, email, phone and role. */
    public void updateByAdmin(Connection connection, long id, String fullName, String email, String phone,
                              String role) throws SQLException {
        String sql = "UPDATE users SET full_name = ?, email = ?, phone = ?, role = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, email);
            ps.setString(3, phone);
            ps.setString(4, role);
            ps.setLong(5, id);
            ps.executeUpdate();
        }
    }

    public void updatePassword(Connection connection, long id, String passwordHash) throws SQLException {
        String sql = "UPDATE users SET password = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    /** Sets account_status (soft delete = INACTIVE). Returns false when the user does not exist. */
    public boolean updateStatus(Connection connection, long id, String accountStatus) throws SQLException {
        String sql = "UPDATE users SET account_status = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, accountStatus);
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        }
    }
}
