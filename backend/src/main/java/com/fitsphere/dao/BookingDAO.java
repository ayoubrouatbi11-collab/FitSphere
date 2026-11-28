package com.fitsphere.dao;

import com.fitsphere.model.Booking;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data access for the {@code bookings} table.
 *
 * <p>Bookings are never deleted: cancelling sets {@code status = 'CANCELLED'},
 * and booking the same class again inserts a new row.</p>
 */
public class BookingDAO {

    private static final String SELECT =
            "SELECT b.id, b.user_id, u.full_name AS user_name, b.class_id, c.name AS class_name, "
            + "t.full_name AS trainer_name, "
            + "DATE_FORMAT(c.class_date, '%Y-%m-%d') AS class_date, "
            + "TIME_FORMAT(c.start_time, '%H:%i:%s') AS start_time, "
            + "TIME_FORMAT(c.end_time, '%H:%i:%s') AS end_time, "
            + "DATE_FORMAT(b.booking_date, '%Y-%m-%dT%H:%i:%s') AS booking_date, b.status, "
            + "(c.class_date < CURRENT_DATE OR (c.class_date = CURRENT_DATE AND c.start_time <= CURRENT_TIME)) "
            + "AS class_started "
            + "FROM bookings b "
            + "JOIN users u ON u.id = b.user_id "
            + "JOIN gym_classes c ON c.id = b.class_id "
            + "JOIN trainers t ON t.id = c.trainer_id";

    private static final String ORDER = " ORDER BY c.class_date DESC, c.start_time DESC, b.id DESC";

    private static Booking map(ResultSet rs) throws SQLException {
        Booking b = new Booking();
        b.setId(rs.getLong("id"));
        b.setUserId(rs.getLong("user_id"));
        b.setUserName(rs.getString("user_name"));
        b.setClassId(rs.getLong("class_id"));
        b.setClassName(rs.getString("class_name"));
        b.setTrainerName(rs.getString("trainer_name"));
        b.setClassDate(rs.getString("class_date"));
        b.setStartTime(rs.getString("start_time"));
        b.setEndTime(rs.getString("end_time"));
        b.setBookingDate(rs.getString("booking_date"));
        b.setStatus(rs.getString("status"));
        b.setClassStarted(rs.getBoolean("class_started"));
        return b;
    }

    private static List<Booking> list(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            List<Booking> bookings = new ArrayList<>();
            while (rs.next()) {
                bookings.add(map(rs));
            }
            return bookings;
        }
    }

    /** A member's complete booking history (BOOKED and CANCELLED), latest class first. */
    public List<Booking> findByUser(Connection connection, long userId) throws SQLException {
        String sql = SELECT + " WHERE b.user_id = ?" + ORDER;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            return list(ps);
        }
    }

    /**
     * Every booking, optionally filtered.
     *
     * @param classId only bookings of this class, or null
     * @param status  BOOKED or CANCELLED, or null
     */
    public List<Booking> findAll(Connection connection, Long classId, String status) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
        if (classId != null) {
            sql.append(" AND b.class_id = ?");
        }
        if (status != null) {
            sql.append(" AND b.status = ?");
        }
        sql.append(ORDER);
        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            int index = 1;
            if (classId != null) {
                ps.setLong(index++, classId);
            }
            if (status != null) {
                ps.setString(index, status);
            }
            return list(ps);
        }
    }

    public Booking findById(Connection connection, long id) throws SQLException {
        String sql = SELECT + " WHERE b.id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** Step 5 of the booking transaction: active bookings of this member for this class. */
    public int countActiveForUserAndClass(Connection connection, long userId, long classId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM bookings WHERE user_id = ? AND class_id = ? AND status = 'BOOKED'";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, classId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Step 6 of the booking transaction: active bookings of this class. */
    public int countActiveForClass(Connection connection, long classId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM bookings WHERE class_id = ? AND status = 'BOOKED'";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, classId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Step 7 of the booking transaction: inserts a new BOOKED row and returns its id. */
    public long insert(Connection connection, long userId, long classId) throws SQLException {
        String sql = "INSERT INTO bookings (user_id, class_id, status) VALUES (?, ?, 'BOOKED')";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, classId);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }

    /**
     * Marks a booking CANCELLED, only if it is still BOOKED.
     *
     * @return true when the booking was changed, false when it was already cancelled
     */
    public boolean cancel(Connection connection, long id) throws SQLException {
        String sql = "UPDATE bookings SET status = 'CANCELLED' WHERE id = ? AND status = 'BOOKED'";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
