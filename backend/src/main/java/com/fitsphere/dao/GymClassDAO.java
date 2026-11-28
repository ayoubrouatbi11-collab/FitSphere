package com.fitsphere.dao;

import com.fitsphere.model.GymClass;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data access for the {@code gym_classes} table.
 *
 * <p>{@code is_bookable} and {@code active_bookings_count} are computed in
 * every query; they are never stored.</p>
 */
public class GymClassDAO {

    /** True while the class start date/time is still in the future. */
    private static final String IN_FUTURE =
            "(c.class_date > CURRENT_DATE OR (c.class_date = CURRENT_DATE AND c.start_time > CURRENT_TIME))";

    private static final String SELECT =
            "SELECT c.id, c.name, c.description, c.trainer_id, t.full_name AS trainer_name, "
            + "DATE_FORMAT(c.class_date, '%Y-%m-%d') AS class_date, "
            + "TIME_FORMAT(c.start_time, '%H:%i:%s') AS start_time, "
            + "TIME_FORMAT(c.end_time, '%H:%i:%s') AS end_time, "
            + "c.capacity, "
            + "(SELECT COUNT(*) FROM bookings b WHERE b.class_id = c.id AND b.status = 'BOOKED') "
            + "AS active_bookings_count, "
            + "c.status, "
            + "(c.status = 'SCHEDULED' AND " + IN_FUTURE + ") AS is_bookable, "
            + "DATE_FORMAT(c.created_at, '%Y-%m-%dT%H:%i:%s') AS created_at "
            + "FROM gym_classes c JOIN trainers t ON t.id = c.trainer_id";

    private static GymClass map(ResultSet rs) throws SQLException {
        GymClass c = new GymClass();
        c.setId(rs.getLong("id"));
        c.setName(rs.getString("name"));
        c.setDescription(rs.getString("description"));
        c.setTrainerId(rs.getLong("trainer_id"));
        c.setTrainerName(rs.getString("trainer_name"));
        c.setClassDate(rs.getString("class_date"));
        c.setStartTime(rs.getString("start_time"));
        c.setEndTime(rs.getString("end_time"));
        c.setCapacity(rs.getInt("capacity"));
        c.setActiveBookingsCount(rs.getInt("active_bookings_count"));
        c.setStatus(rs.getString("status"));
        c.setBookable(rs.getBoolean("is_bookable"));
        c.setCreatedAt(rs.getString("created_at"));
        return c;
    }

    /**
     * Lists classes.
     *
     * @param status      SCHEDULED, CANCELLED or COMPLETED, or null for every status
     * @param includePast when false, classes whose start date/time has passed are left out
     *                    and the list runs from the next class onwards; when true the
     *                    list is complete and runs from the most recent class backwards
     */
    public List<GymClass> findAll(Connection connection, String status, boolean includePast) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
        if (status != null) {
            sql.append(" AND c.status = ?");
        }
        if (!includePast) {
            sql.append(" AND ").append(IN_FUTURE);
        }
        sql.append(includePast
                ? " ORDER BY c.class_date DESC, c.start_time DESC, c.id DESC"
                : " ORDER BY c.class_date, c.start_time, c.id");
        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            if (status != null) {
                ps.setString(1, status);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<GymClass> classes = new ArrayList<>();
                while (rs.next()) {
                    classes.add(map(rs));
                }
                return classes;
            }
        }
    }

    public GymClass findById(Connection connection, long id) throws SQLException {
        String sql = SELECT + " WHERE c.id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /**
     * Step 2 of the booking transaction: acquires an exclusive row lock on the
     * class ({@code SELECT ... FOR UPDATE}), which serializes all concurrent
     * booking attempts for it. Must be called inside a transaction.
     *
     * @return the locked class with id, capacity, status and bookable set, or null when it does not exist
     */
    public GymClass lockForBooking(Connection connection, long id) throws SQLException {
        String sql = "SELECT c.id, c.capacity, c.status, c.class_date, c.start_time, "
                + IN_FUTURE + " AS in_future "
                + "FROM gym_classes c WHERE c.id = ? FOR UPDATE";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                GymClass c = new GymClass();
                c.setId(rs.getLong("id"));
                c.setCapacity(rs.getInt("capacity"));
                c.setStatus(rs.getString("status"));
                c.setBookable("SCHEDULED".equals(c.getStatus()) && rs.getBoolean("in_future"));
                return c;
            }
        }
    }

    /** Inserts a SCHEDULED class and returns its id. Date is YYYY-MM-DD, times are HH:mm:ss. */
    public long insert(Connection connection, String name, String description, long trainerId,
                       String classDate, String startTime, String endTime, int capacity) throws SQLException {
        String sql = "INSERT INTO gym_classes "
                + "(name, description, trainer_id, class_date, start_time, end_time, capacity, status) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, 'SCHEDULED')";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            DaoSupport.setNullableString(ps, 2, description);
            ps.setLong(3, trainerId);
            ps.setString(4, classDate);
            ps.setString(5, startTime);
            ps.setString(6, endTime);
            ps.setInt(7, capacity);
            ps.executeUpdate();
            return DaoSupport.generatedId(ps);
        }
    }

    public void update(Connection connection, long id, String name, String description, long trainerId,
                       String classDate, String startTime, String endTime, int capacity) throws SQLException {
        String sql = "UPDATE gym_classes SET name = ?, description = ?, trainer_id = ?, class_date = ?, "
                + "start_time = ?, end_time = ?, capacity = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            DaoSupport.setNullableString(ps, 2, description);
            ps.setLong(3, trainerId);
            ps.setString(4, classDate);
            ps.setString(5, startTime);
            ps.setString(6, endTime);
            ps.setInt(7, capacity);
            ps.setLong(8, id);
            ps.executeUpdate();
        }
    }

    /** Sets the class status. Returns false when the class does not exist. */
    public boolean updateStatus(Connection connection, long id, String status) throws SQLException {
        String sql = "UPDATE gym_classes SET status = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        }
    }
}
