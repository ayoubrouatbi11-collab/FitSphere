package com.fitsphere.servlet;

import com.fitsphere.config.AppConfig;
import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.MembershipPlanDAO;
import com.fitsphere.dao.PaymentDAO;
import com.fitsphere.dao.SubscriptionDAO;
import com.fitsphere.dao.UserDAO;
import com.fitsphere.model.MembershipPlan;
import com.fitsphere.model.Payment;
import com.fitsphere.model.Subscription;
import com.fitsphere.model.User;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.DateUtil;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.PasswordUtil;
import com.fitsphere.util.ResponseMapper;
import com.google.gson.JsonObject;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * User endpoints (docs/API_CONTRACT.md sections 4 and 5), mapped on /api/users/*.
 *
 * <p>Member self-service: GET/PUT /users/me, PUT /users/me/password.<br>
 * Administration: GET/POST /users, GET/PUT/DELETE /users/{id}, PUT /users/{id}/status.</p>
 */
public class UserServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private final transient UserDAO userDAO = new UserDAO();
    private final transient MembershipPlanDAO planDAO = new MembershipPlanDAO();
    private final transient SubscriptionDAO subscriptionDAO = new SubscriptionDAO();
    private final transient PaymentDAO paymentDAO = new PaymentDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 0) {
            listUsers(request, response);
        } else if (path.length == 1 && "me".equals(path[0])) {
            JsonUtil.write(response, 200, ResponseMapper.user(currentUser(request)));
        } else if (path.length == 1) {
            long id = pathId(path[0], "User");
            try (Connection connection = DatabaseConnection.getConnection()) {
                JsonUtil.write(response, 200, ResponseMapper.userWithCreatedAt(requireUser(connection, id)));
            }
        } else {
            throw endpointNotFound();
        }
    }

    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 0) {
            createMember(request, response);
        } else {
            throw endpointNotFound();
        }
    }

    @Override
    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1 && "me".equals(path[0])) {
            updateOwnProfile(request, response);
        } else if (path.length == 2 && "me".equals(path[0]) && "password".equals(path[1])) {
            changeOwnPassword(request, response);
        } else if (path.length == 1) {
            updateUser(request, response, pathId(path[0], "User"));
        } else if (path.length == 2 && "status".equals(path[1])) {
            updateStatus(request, response, pathId(path[0], "User"));
        } else {
            throw endpointNotFound();
        }
    }

    @Override
    protected void handleDelete(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1 && !"me".equals(path[0])) {
            softDelete(request, response, pathId(path[0], "User"));
        } else {
            throw endpointNotFound();
        }
    }

    private User requireUser(Connection connection, long id) throws SQLException {
        User user = userDAO.findById(connection, id);
        if (user == null) {
            throw ApiException.notFound("User");
        }
        return user;
    }

    // ------------------------------------------------------------------
    // Member self-service
    // ------------------------------------------------------------------

    /** PUT /users/me — only fullName and phone; email, role and status in the payload are ignored. */
    private void updateOwnProfile(HttpServletRequest request, HttpServletResponse response)
            throws IOException, SQLException {
        User me = currentUser(request);
        JsonObject body = JsonUtil.readObject(request);
        String fullName = requireString(body, "fullName", "Full name", 100);
        String phone = optionalPhone(body, "phone");

        try (Connection connection = DatabaseConnection.getConnection()) {
            userDAO.updateProfile(connection, me.getId(), fullName, phone);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Profile updated successfully");
            result.put("user", ResponseMapper.user(requireUser(connection, me.getId())));
            JsonUtil.write(response, 200, result);
        }
    }

    /** PUT /users/me/password */
    private void changeOwnPassword(HttpServletRequest request, HttpServletResponse response)
            throws IOException, SQLException {
        User me = currentUser(request);
        JsonObject body = JsonUtil.readObject(request);
        String currentPassword = rawString(body, "currentPassword");
        if (currentPassword == null || currentPassword.isEmpty()) {
            throw ApiException.validation("Current password is required.");
        }
        if (!PasswordUtil.verify(currentPassword, me.getPassword())) {
            throw ApiException.invalidCurrentPassword();
        }
        String newPassword = requirePassword(body, "newPassword", "New password");

        try (Connection connection = DatabaseConnection.getConnection()) {
            userDAO.updatePassword(connection, me.getId(), PasswordUtil.hash(newPassword));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Password changed successfully");
        JsonUtil.write(response, 200, result);
    }

    // ------------------------------------------------------------------
    // Administration
    // ------------------------------------------------------------------

    /** GET /users?role=MEMBER|ADMIN|ALL&status=ACTIVE|INACTIVE (role defaults to MEMBER). */
    private void listUsers(HttpServletRequest request, HttpServletResponse response)
            throws IOException, SQLException {
        String roleParam = request.getParameter("role");
        String role = (roleParam == null || roleParam.isBlank()) ? AppConfig.ROLE_MEMBER : roleParam.trim().toUpperCase();
        if ("ALL".equals(role)) {
            role = null;
        } else if (!AppConfig.ROLE_MEMBER.equals(role) && !AppConfig.ROLE_ADMIN.equals(role)) {
            throw ApiException.validation("role must be MEMBER, ADMIN or ALL.");
        }

        String statusParam = request.getParameter("status");
        String status = null;
        if (statusParam != null && !statusParam.isBlank()) {
            status = statusParam.trim().toUpperCase();
            if (!AppConfig.STATUS_ACTIVE.equals(status) && !AppConfig.STATUS_INACTIVE.equals(status)) {
                throw ApiException.validation("status must be ACTIVE or INACTIVE.");
            }
        }

        try (Connection connection = DatabaseConnection.getConnection()) {
            List<User> users = userDAO.findAll(connection, role, status);
            JsonUtil.write(response, 200, ResponseMapper.list(users, ResponseMapper::userWithCreatedAt));
        }
    }

    /**
     * POST /users — unified member creation (3-in-1 workflow). Creates the
     * member account, the initial subscription and its payment in one atomic
     * transaction. All eight fields are mandatory.
     */
    private void createMember(HttpServletRequest request, HttpServletResponse response)
            throws IOException, SQLException {
        JsonObject body = JsonUtil.readObject(request);
        // 1. Validate every required field and the password policy.
        String fullName = requireString(body, "fullName", "Full name", 100);
        String email = requireEmail(body, "email", "Email");
        String phone = requirePhone(body, "phone");
        String password = requirePassword(body, "password", "Password");
        long planId = requireId(body, "planId", "Plan");
        LocalDate startDate = requireDate(body, "startDate", "Start date");
        BigDecimal amount = requireAmount(body, "amount", "Amount");
        LocalDate paymentDate = requireDate(body, "paymentDate", "Payment date");

        // 4. Hash the password (done before opening the transaction: BCrypt is slow by design).
        String passwordHash = PasswordUtil.hash(password);

        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                // 2. Unique email.
                if (userDAO.emailExists(connection, email, 0)) {
                    throw ApiException.emailAlreadyExists();
                }
                // 3. The plan must exist and be active.
                MembershipPlan plan = planDAO.findById(connection, planId);
                if (plan == null) {
                    throw ApiException.validation("The selected plan does not exist.");
                }
                if (!plan.isActive()) {
                    throw ApiException.validation("The selected plan is not active.");
                }
                // 5. Member account.
                long userId = userDAO.insertMember(connection, fullName, email, passwordHash, phone);
                // 6. Inclusive end date.
                LocalDate endDate = DateUtil.subscriptionEndDate(startDate, plan.getDurationMonths());
                // 7. Initial subscription.
                long subscriptionId = subscriptionDAO.insert(connection, userId, planId,
                        startDate.toString(), endDate.toString());
                // 8. Payment.
                long paymentId = paymentDAO.insert(connection, userId, subscriptionId, amount,
                        paymentDate.toString());

                User user = userDAO.findById(connection, userId);
                Subscription subscription = subscriptionDAO.findById(connection, subscriptionId);
                Payment payment = paymentDAO.findById(connection, paymentId);
                // 9. Commit atomically.
                connection.commit();

                Map<String, Object> subscriptionJson = new LinkedHashMap<>();
                subscriptionJson.put("id", subscription.getId());
                subscriptionJson.put("planId", subscription.getPlanId());
                subscriptionJson.put("startDate", subscription.getStartDate());
                subscriptionJson.put("endDate", subscription.getEndDate());
                subscriptionJson.put("status", subscription.getStatus());

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("message", "Member created successfully with initial subscription and payment");
                result.put("user", ResponseMapper.user(user));
                result.put("subscription", subscriptionJson);
                result.put("payment", ResponseMapper.paymentSummary(payment));
                JsonUtil.write(response, 201, result);
            } catch (SQLIntegrityConstraintViolationException e) {
                // Two administrators created the same email at the same moment.
                connection.rollback();
                throw ApiException.emailAlreadyExists();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /** PUT /users/{id} — fullName, email, phone and optionally role. */
    private void updateUser(HttpServletRequest request, HttpServletResponse response, long id)
            throws IOException, SQLException {
        User admin = currentUser(request);
        JsonObject body = JsonUtil.readObject(request);
        String fullName = requireString(body, "fullName", "Full name", 100);
        String email = requireEmail(body, "email", "Email");
        String phone = optionalPhone(body, "phone");

        try (Connection connection = DatabaseConnection.getConnection()) {
            User existing = requireUser(connection, id);
            String role = existing.getRole();
            if (body.has("role") && !body.get("role").isJsonNull()) {
                role = requireOneOf(body, "role", "Role", AppConfig.ROLE_ADMIN, AppConfig.ROLE_MEMBER);
            }
            if (id == admin.getId() && !AppConfig.ROLE_ADMIN.equals(role)) {
                throw ApiException.validation("You cannot remove your own administrator role.");
            }
            if (userDAO.emailExists(connection, email, id)) {
                throw ApiException.emailAlreadyExists();
            }
            userDAO.updateByAdmin(connection, id, fullName, email, phone, role);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "User updated successfully");
            result.put("user", ResponseMapper.user(requireUser(connection, id)));
            JsonUtil.write(response, 200, result);
        }
    }

    /** PUT /users/{id}/status — activate or deactivate. */
    private void updateStatus(HttpServletRequest request, HttpServletResponse response, long id)
            throws IOException, SQLException {
        User admin = currentUser(request);
        JsonObject body = JsonUtil.readObject(request);
        String status = requireOneOf(body, "accountStatus", "Account status",
                AppConfig.STATUS_ACTIVE, AppConfig.STATUS_INACTIVE);
        if (id == admin.getId() && AppConfig.STATUS_INACTIVE.equals(status)) {
            throw ApiException.validation("You cannot deactivate your own account.");
        }
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!userDAO.updateStatus(connection, id, status)) {
                throw ApiException.notFound("User");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "User status updated to " + status);
        result.put("id", id);
        result.put("accountStatus", status);
        JsonUtil.write(response, 200, result);
    }

    /** DELETE /users/{id} — soft delete: the account becomes INACTIVE, nothing is removed. */
    private void softDelete(HttpServletRequest request, HttpServletResponse response, long id)
            throws IOException, SQLException {
        User admin = currentUser(request);
        if (id == admin.getId()) {
            throw ApiException.validation("You cannot deactivate your own account.");
        }
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!userDAO.updateStatus(connection, id, AppConfig.STATUS_INACTIVE)) {
                throw ApiException.notFound("User");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Member account deactivated successfully (Soft Delete)");
        result.put("id", id);
        result.put("accountStatus", AppConfig.STATUS_INACTIVE);
        JsonUtil.write(response, 200, result);
    }
}
