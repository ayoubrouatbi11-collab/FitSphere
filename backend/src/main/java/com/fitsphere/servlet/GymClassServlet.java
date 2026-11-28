package com.fitsphere.servlet;

import com.fitsphere.config.AppConfig;
import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.GymClassDAO;
import com.fitsphere.dao.TrainerDAO;
import com.fitsphere.model.GymClass;
import com.fitsphere.model.Trainer;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.DateUtil;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.ResponseMapper;
import com.google.gson.JsonObject;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gym class endpoints (docs/API_CONTRACT.md section 10), mapped on /api/classes/*.
 * Public: GET /classes, GET /classes/{id}. Administrator: create, update,
 * cancel and complete.
 */
public class GymClassServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private static final String SCHEDULED = "SCHEDULED";
    private static final String CANCELLED = "CANCELLED";
    private static final String COMPLETED = "COMPLETED";

    private final transient GymClassDAO classDAO = new GymClassDAO();
    private final transient TrainerDAO trainerDAO = new TrainerDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 0) {
            list(request, response);
        } else if (path.length == 1) {
            long id = pathId(path[0], "Class");
            try (Connection connection = DatabaseConnection.getConnection()) {
                JsonUtil.write(response, 200, ResponseMapper.gymClass(requireClass(connection, id)));
            }
        } else {
            throw endpointNotFound();
        }
    }

    /**
     * GET /classes. Visitors and members always get SCHEDULED classes that
     * have not started yet. Administrators may also pass
     * status=SCHEDULED|CANCELLED|COMPLETED|ALL and includePast=true.
     */
    private void list(HttpServletRequest request, HttpServletResponse response) throws IOException, SQLException {
        String status = SCHEDULED;
        boolean includePast = false;
        if (isAdmin(optionalUser(request))) {
            String statusParam = request.getParameter("status");
            if (statusParam != null && !statusParam.isBlank()) {
                String value = statusParam.trim().toUpperCase();
                if ("ALL".equals(value)) {
                    status = null;
                } else if (SCHEDULED.equals(value) || CANCELLED.equals(value) || COMPLETED.equals(value)) {
                    status = value;
                } else {
                    throw ApiException.validation("status must be SCHEDULED, CANCELLED, COMPLETED or ALL.");
                }
            }
            includePast = "true".equalsIgnoreCase(request.getParameter("includePast"));
        }
        try (Connection connection = DatabaseConnection.getConnection()) {
            List<GymClass> classes = classDAO.findAll(connection, status, includePast);
            JsonUtil.write(response, 200, ResponseMapper.list(classes, ResponseMapper::gymClass));
        }
    }

    private GymClass requireClass(Connection connection, long id) throws SQLException {
        GymClass gymClass = classDAO.findById(connection, id);
        if (gymClass == null) {
            throw ApiException.notFound("Class");
        }
        return gymClass;
    }

    /** POST /classes */
    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 0) {
            throw endpointNotFound();
        }
        ClassInput input = ClassInput.read(JsonUtil.readObject(request));
        if (input.classDate.isBefore(AppConfig.today())) {
            throw ApiException.validation("Class date cannot be in the past.");
        }
        try (Connection connection = DatabaseConnection.getConnection()) {
            requireAssignableTrainer(connection, input.trainerId, null);
            long id = classDAO.insert(connection, input.name, input.description, input.trainerId,
                    input.classDate.toString(), DateUtil.formatTime(input.startTime),
                    DateUtil.formatTime(input.endTime), input.capacity);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Class created successfully");
            result.put("class", ResponseMapper.gymClassSummary(requireClass(connection, id)));
            JsonUtil.write(response, 201, result);
        }
    }

    @Override
    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1) {
            update(request, response, pathId(path[0], "Class"));
        } else if (path.length == 2 && "cancel".equals(path[1])) {
            changeStatus(response, pathId(path[0], "Class"), CANCELLED, "Class cancelled successfully");
        } else if (path.length == 2 && "complete".equals(path[1])) {
            changeStatus(response, pathId(path[0], "Class"), COMPLETED, "Class marked as completed");
        } else {
            throw endpointNotFound();
        }
    }

    /** PUT /classes/{id} */
    private void update(HttpServletRequest request, HttpServletResponse response, long id)
            throws IOException, SQLException {
        ClassInput input = ClassInput.read(JsonUtil.readObject(request));
        try (Connection connection = DatabaseConnection.getConnection()) {
            GymClass existing = requireClass(connection, id);
            boolean dateChanged = !input.classDate.toString().equals(existing.getClassDate());
            if (dateChanged && input.classDate.isBefore(AppConfig.today())) {
                throw ApiException.validation("Class date cannot be in the past.");
            }
            if (input.capacity < existing.getActiveBookingsCount()) {
                throw ApiException.validation("Capacity cannot be lower than the "
                        + existing.getActiveBookingsCount() + " seats already booked.");
            }
            requireAssignableTrainer(connection, input.trainerId, existing.getTrainerId());
            classDAO.update(connection, id, input.name, input.description, input.trainerId,
                    input.classDate.toString(), DateUtil.formatTime(input.startTime),
                    DateUtil.formatTime(input.endTime), input.capacity);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Class updated successfully");
            result.put("class", ResponseMapper.gymClassSummary(requireClass(connection, id)));
            JsonUtil.write(response, 200, result);
        }
    }

    /**
     * The trainer must exist. Inactive trainers cannot be assigned to new
     * classes; an existing class may keep the trainer it already has.
     */
    private void requireAssignableTrainer(Connection connection, long trainerId, Long currentTrainerId)
            throws SQLException {
        Trainer trainer = trainerDAO.findById(connection, trainerId);
        if (trainer == null) {
            throw ApiException.validation("The selected trainer does not exist.");
        }
        boolean keepsCurrent = currentTrainerId != null && currentTrainerId == trainerId;
        if (!trainer.isActive() && !keepsCurrent) {
            throw ApiException.validation("Inactive trainers cannot be assigned to classes.");
        }
    }

    /** PUT /classes/{id}/cancel and /complete. Bookings are preserved either way. */
    private void changeStatus(HttpServletResponse response, long id, String newStatus, String message)
            throws IOException, SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            GymClass existing = requireClass(connection, id);
            if (!SCHEDULED.equals(existing.getStatus())) {
                throw ApiException.validation("Only a scheduled class can be changed; this one is "
                        + existing.getStatus().toLowerCase() + ".");
            }
            classDAO.updateStatus(connection, id, newStatus);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", message);
        result.put("id", id);
        result.put("status", newStatus);
        JsonUtil.write(response, 200, result);
    }

    /** Validated request body shared by create and update. */
    private static final class ClassInput {
        String name;
        String description;
        long trainerId;
        LocalDate classDate;
        LocalTime startTime;
        LocalTime endTime;
        int capacity;

        static ClassInput read(JsonObject body) {
            ClassInput input = new ClassInput();
            input.name = requireString(body, "name", "Class name", 100);
            input.description = optionalString(body, "description", "Description", 2000);
            input.trainerId = requireId(body, "trainerId", "Trainer");
            input.classDate = requireDate(body, "classDate", "Class date");
            input.startTime = requireTime(body, "startTime", "Start time");
            input.endTime = requireTime(body, "endTime", "End time");
            input.capacity = requirePositiveInt(body, "capacity", "Capacity");
            if (!input.endTime.isAfter(input.startTime)) {
                throw ApiException.validation("End time must be later than start time.");
            }
            return input;
        }
    }
}
