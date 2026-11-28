package com.fitsphere.servlet;

import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.BookingDAO;
import com.fitsphere.dao.GymClassDAO;
import com.fitsphere.dao.SubscriptionDAO;
import com.fitsphere.model.Booking;
import com.fitsphere.model.GymClass;
import com.fitsphere.model.User;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.ResponseMapper;
import com.google.gson.JsonObject;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Booking endpoints (docs/API_CONTRACT.md section 11), mapped on /api/bookings/*:
 * POST /bookings (member), GET /bookings/my (member), PUT /bookings/{id}/cancel
 * (owner or admin), GET /bookings (admin oversight).
 */
public class BookingServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private final transient BookingDAO bookingDAO = new BookingDAO();
    private final transient GymClassDAO classDAO = new GymClassDAO();
    private final transient SubscriptionDAO subscriptionDAO = new SubscriptionDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 0) {
            listAll(request, response);
        } else if (path.length == 1 && "my".equals(path[0])) {
            User me = currentUser(request);
            try (Connection connection = DatabaseConnection.getConnection()) {
                List<Booking> mine = bookingDAO.findByUser(connection, me.getId());
                JsonUtil.write(response, 200, ResponseMapper.list(mine, ResponseMapper::memberBooking));
            }
        } else {
            throw endpointNotFound();
        }
    }

    /** GET /bookings?classId=1&status=BOOKED — administrative oversight. */
    private void listAll(HttpServletRequest request, HttpServletResponse response)
            throws IOException, SQLException {
        Long classId = null;
        String classParam = request.getParameter("classId");
        if (classParam != null && !classParam.isBlank()) {
            try {
                classId = Long.parseLong(classParam.trim());
            } catch (NumberFormatException e) {
                throw ApiException.validation("classId must be a number.");
            }
        }
        String status = null;
        String statusParam = request.getParameter("status");
        if (statusParam != null && !statusParam.isBlank()) {
            status = statusParam.trim().toUpperCase();
            if (!"BOOKED".equals(status) && !"CANCELLED".equals(status)) {
                throw ApiException.validation("status must be BOOKED or CANCELLED.");
            }
        }
        try (Connection connection = DatabaseConnection.getConnection()) {
            List<Booking> bookings = bookingDAO.findAll(connection, classId, status);
            JsonUtil.write(response, 200, ResponseMapper.list(bookings, ResponseMapper::booking));
        }
    }

    /**
     * POST /bookings — the strict 8-step transactional sequence of the API
     * contract. The class row is locked first, so every concurrent attempt for
     * the same class waits its turn and the duplicate and capacity checks can
     * never be raced.
     */
    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 0) {
            throw endpointNotFound();
        }
        User me = currentUser(request);
        long classId = requireId(JsonUtil.readObject(request), "classId", "Class");

        try (Connection connection = DatabaseConnection.getConnection()) {
            // 1. Begin transaction.
            connection.setAutoCommit(false);
            try {
                // 2. Lock the class row (SELECT ... FOR UPDATE).
                GymClass gymClass = classDAO.lockForBooking(connection, classId);
                if (gymClass == null) {
                    throw ApiException.notFound("Class");
                }
                // 3. The member needs a currently valid subscription.
                if (!subscriptionDAO.hasValidSubscription(connection, me.getId())) {
                    throw ApiException.subscriptionRequired();
                }
                // 4. The class must be SCHEDULED and still in the future.
                if (!gymClass.isBookable()) {
                    throw ApiException.classNotBookable();
                }
                // 5. No existing active booking by this member for this class.
                if (bookingDAO.countActiveForUserAndClass(connection, me.getId(), classId) > 0) {
                    throw ApiException.duplicateBooking();
                }
                // 6. Remaining capacity.
                if (bookingDAO.countActiveForClass(connection, classId) >= gymClass.getCapacity()) {
                    throw ApiException.classFull();
                }
                // 7. Insert a new booking row (earlier cancellations stay as history).
                long bookingId = bookingDAO.insert(connection, me.getId(), classId);
                Booking booking = bookingDAO.findById(connection, bookingId);
                // 8. Commit, releasing the row lock.
                connection.commit();

                Map<String, Object> bookingJson = new LinkedHashMap<>();
                bookingJson.put("id", booking.getId());
                bookingJson.put("classId", booking.getClassId());
                bookingJson.put("bookingDate", booking.getBookingDate());
                bookingJson.put("status", booking.getStatus());

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("message", "Class booked successfully");
                result.put("booking", bookingJson);
                JsonUtil.write(response, 201, result);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /**
     * PUT /bookings/{id}/cancel — a member may cancel only their own booking
     * and only before the class starts; an administrator may cancel any
     * booking. The row is kept with status CANCELLED and the seat is released.
     */
    @Override
    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 2 || !"cancel".equals(path[1])) {
            throw endpointNotFound();
        }
        User me = currentUser(request);
        long id = pathId(path[0], "Booking");

        try (Connection connection = DatabaseConnection.getConnection()) {
            Booking booking = bookingDAO.findById(connection, id);
            if (booking == null) {
                throw ApiException.notFound("Booking");
            }
            if (!isAdmin(me)) {
                if (!booking.getUserId().equals(me.getId())) {
                    throw ApiException.accessDenied("You can only cancel your own bookings.");
                }
                if ("BOOKED".equals(booking.getStatus()) && booking.isClassStarted()) {
                    throw ApiException.validation("This class has already started; the booking can no longer be cancelled.");
                }
            }
            if (!bookingDAO.cancel(connection, id)) {
                throw ApiException.validation("This booking is already cancelled.");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Booking cancelled successfully");
        result.put("bookingId", id);
        result.put("status", "CANCELLED");
        JsonUtil.write(response, 200, result);
    }
}
