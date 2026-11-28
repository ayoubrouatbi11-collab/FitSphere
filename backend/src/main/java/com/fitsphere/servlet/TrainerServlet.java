package com.fitsphere.servlet;

import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.TrainerDAO;
import com.fitsphere.model.Trainer;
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
 * Trainer endpoints (docs/API_CONTRACT.md section 6), mapped on /api/trainers/*.
 * Public: GET /trainers, GET /trainers/{id}. Administrator: create, update,
 * activate/deactivate and soft delete.
 */
public class TrainerServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private final transient TrainerDAO trainerDAO = new TrainerDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        boolean admin = isAdmin(optionalUser(request));
        if (path.length == 0) {
            // "all=true" is honoured for administrators only and ignored for everyone else.
            boolean includeInactive = admin && "true".equalsIgnoreCase(request.getParameter("all"));
            try (Connection connection = DatabaseConnection.getConnection()) {
                List<Trainer> trainers = trainerDAO.findAll(connection, includeInactive);
                JsonUtil.write(response, 200, ResponseMapper.list(trainers, ResponseMapper::trainer));
            }
        } else if (path.length == 1) {
            long id = pathId(path[0], "Trainer");
            try (Connection connection = DatabaseConnection.getConnection()) {
                Trainer trainer = trainerDAO.findById(connection, id);
                if (trainer == null || (!trainer.isActive() && !admin)) {
                    throw ApiException.notFound("Trainer");
                }
                JsonUtil.write(response, 200, ResponseMapper.trainer(trainer));
            }
        } else {
            throw endpointNotFound();
        }
    }

    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 0) {
            throw endpointNotFound();
        }
        JsonObject body = JsonUtil.readObject(request);
        String fullName = requireString(body, "fullName", "Full name", 100);
        String specialization = requireString(body, "specialization", "Specialization", 100);
        String phone = optionalPhone(body, "phone");
        String email = optionalEmail(body, "email", "Email");

        try (Connection connection = DatabaseConnection.getConnection()) {
            if (email != null && trainerDAO.emailExists(connection, email, 0)) {
                throw ApiException.emailAlreadyExists();
            }
            long id = trainerDAO.insert(connection, fullName, specialization, phone, email);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Trainer created successfully");
            result.put("trainer", ResponseMapper.trainer(trainerDAO.findById(connection, id)));
            JsonUtil.write(response, 201, result);
        }
    }

    @Override
    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1) {
            update(request, response, pathId(path[0], "Trainer"));
        } else if (path.length == 2 && "status".equals(path[1])) {
            long id = pathId(path[0], "Trainer");
            boolean active = requireBoolean(JsonUtil.readObject(request), "isActive", "isActive");
            setActive(response, id, active,
                    active ? "Trainer activated successfully" : "Trainer deactivated successfully");
        } else {
            throw endpointNotFound();
        }
    }

    /** DELETE /trainers/{id} — soft delete: is_active = FALSE, class history is preserved. */
    @Override
    protected void handleDelete(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 1) {
            throw endpointNotFound();
        }
        setActive(response, pathId(path[0], "Trainer"), false, "Trainer deactivated successfully (Soft Delete)");
    }

    private void update(HttpServletRequest request, HttpServletResponse response, long id)
            throws IOException, SQLException {
        JsonObject body = JsonUtil.readObject(request);
        String fullName = requireString(body, "fullName", "Full name", 100);
        String specialization = requireString(body, "specialization", "Specialization", 100);
        String phone = optionalPhone(body, "phone");
        String email = optionalEmail(body, "email", "Email");

        try (Connection connection = DatabaseConnection.getConnection()) {
            if (trainerDAO.findById(connection, id) == null) {
                throw ApiException.notFound("Trainer");
            }
            if (email != null && trainerDAO.emailExists(connection, email, id)) {
                throw ApiException.emailAlreadyExists();
            }
            trainerDAO.update(connection, id, fullName, specialization, phone, email);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Trainer updated successfully");
            result.put("trainer", ResponseMapper.trainer(trainerDAO.findById(connection, id)));
            JsonUtil.write(response, 200, result);
        }
    }

    private void setActive(HttpServletResponse response, long id, boolean active, String message)
            throws IOException, SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!trainerDAO.setActive(connection, id, active)) {
                throw ApiException.notFound("Trainer");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", message);
        result.put("id", id);
        result.put("isActive", active);
        JsonUtil.write(response, 200, result);
    }
}
