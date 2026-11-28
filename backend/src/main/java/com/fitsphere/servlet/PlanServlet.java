package com.fitsphere.servlet;

import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.MembershipPlanDAO;
import com.fitsphere.model.MembershipPlan;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.ResponseMapper;
import com.google.gson.JsonObject;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Membership plan endpoints (docs/API_CONTRACT.md section 7), mapped on /api/plans/*.
 * Public: GET /plans, GET /plans/{id}. Administrator: create, update,
 * activate/deactivate and soft delete.
 */
public class PlanServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private final transient MembershipPlanDAO planDAO = new MembershipPlanDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        boolean admin = isAdmin(optionalUser(request));
        if (path.length == 0) {
            boolean includeInactive = admin && "true".equalsIgnoreCase(request.getParameter("all"));
            try (Connection connection = DatabaseConnection.getConnection()) {
                List<MembershipPlan> plans = planDAO.findAll(connection, includeInactive);
                JsonUtil.write(response, 200, ResponseMapper.list(plans, ResponseMapper::plan));
            }
        } else if (path.length == 1) {
            long id = pathId(path[0], "Plan");
            try (Connection connection = DatabaseConnection.getConnection()) {
                MembershipPlan plan = planDAO.findById(connection, id);
                if (plan == null || (!plan.isActive() && !admin)) {
                    throw ApiException.notFound("Plan");
                }
                JsonUtil.write(response, 200, ResponseMapper.plan(plan));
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
        String name = requireString(body, "name", "Plan name", 100);
        int durationMonths = requirePositiveInt(body, "durationMonths", "Duration in months");
        BigDecimal price = requireAmount(body, "price", "Price");
        String description = optionalString(body, "description", "Description", 2000);

        try (Connection connection = DatabaseConnection.getConnection()) {
            if (planDAO.nameExists(connection, name, 0)) {
                throw ApiException.validation("A plan with this name already exists.");
            }
            long id = planDAO.insert(connection, name, durationMonths, price, description);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Plan created successfully");
            result.put("plan", ResponseMapper.plan(planDAO.findById(connection, id)));
            JsonUtil.write(response, 201, result);
        }
    }

    @Override
    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1) {
            update(request, response, pathId(path[0], "Plan"));
        } else if (path.length == 2 && "status".equals(path[1])) {
            long id = pathId(path[0], "Plan");
            boolean active = requireBoolean(JsonUtil.readObject(request), "isActive", "isActive");
            setActive(response, id, active, active ? "Plan activated successfully" : "Plan deactivated successfully");
        } else {
            throw endpointNotFound();
        }
    }

    /** DELETE /plans/{id} — soft delete: is_active = FALSE, historical subscriptions keep the plan. */
    @Override
    protected void handleDelete(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 1) {
            throw endpointNotFound();
        }
        setActive(response, pathId(path[0], "Plan"), false, "Plan deactivated successfully (Soft Delete)");
    }

    private void update(HttpServletRequest request, HttpServletResponse response, long id)
            throws IOException, SQLException {
        JsonObject body = JsonUtil.readObject(request);
        String name = requireString(body, "name", "Plan name", 100);
        int durationMonths = requirePositiveInt(body, "durationMonths", "Duration in months");
        BigDecimal price = requireAmount(body, "price", "Price");
        String description = optionalString(body, "description", "Description", 2000);

        try (Connection connection = DatabaseConnection.getConnection()) {
            if (planDAO.findById(connection, id) == null) {
                throw ApiException.notFound("Plan");
            }
            if (planDAO.nameExists(connection, name, id)) {
                throw ApiException.validation("A plan with this name already exists.");
            }
            planDAO.update(connection, id, name, durationMonths, price, description);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Plan updated successfully");
            result.put("plan", ResponseMapper.plan(planDAO.findById(connection, id)));
            JsonUtil.write(response, 200, result);
        }
    }

    private void setActive(HttpServletResponse response, long id, boolean active, String message)
            throws IOException, SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!planDAO.setActive(connection, id, active)) {
                throw ApiException.notFound("Plan");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", message);
        result.put("id", id);
        result.put("isActive", active);
        JsonUtil.write(response, 200, result);
    }
}
