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
import com.fitsphere.util.ResponseMapper;
import com.google.gson.JsonObject;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Subscription endpoints (docs/API_CONTRACT.md section 8), mapped on /api/subscriptions/*:
 * GET /subscriptions/my (member), GET /subscriptions (admin), GET /subscriptions/{id}
 * (admin or owner), POST /subscriptions (admin renewal), PUT /subscriptions/{id}/cancel (admin).
 */
public class SubscriptionServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private final transient SubscriptionDAO subscriptionDAO = new SubscriptionDAO();
    private final transient MembershipPlanDAO planDAO = new MembershipPlanDAO();
    private final transient PaymentDAO paymentDAO = new PaymentDAO();
    private final transient UserDAO userDAO = new UserDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        User me = currentUser(request);
        if (path.length == 0) {
            try (Connection connection = DatabaseConnection.getConnection()) {
                List<Subscription> all = subscriptionDAO.findAll(connection);
                JsonUtil.write(response, 200, ResponseMapper.list(all, ResponseMapper::subscription));
            }
        } else if (path.length == 1 && "my".equals(path[0])) {
            try (Connection connection = DatabaseConnection.getConnection()) {
                List<Subscription> mine = subscriptionDAO.findByUser(connection, me.getId());
                JsonUtil.write(response, 200, ResponseMapper.list(mine, ResponseMapper::memberSubscription));
            }
        } else if (path.length == 1) {
            long id = pathId(path[0], "Subscription");
            try (Connection connection = DatabaseConnection.getConnection()) {
                Subscription subscription = subscriptionDAO.findById(connection, id);
                if (subscription == null) {
                    throw ApiException.notFound("Subscription");
                }
                // Ownership: administrators see everything, members only their own.
                if (!isAdmin(me) && !subscription.getUserId().equals(me.getId())) {
                    throw ApiException.accessDenied();
                }
                JsonUtil.write(response, 200, ResponseMapper.subscription(subscription));
            }
        } else {
            throw endpointNotFound();
        }
    }

    /**
     * POST /subscriptions — renewal for an existing member: a new subscription
     * and its payment are inserted in one atomic transaction. Earlier
     * subscriptions are left untouched as history.
     */
    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 0) {
            throw endpointNotFound();
        }
        JsonObject body = JsonUtil.readObject(request);
        long userId = requireId(body, "userId", "Member");
        long planId = requireId(body, "planId", "Plan");
        LocalDate startDate = requireDate(body, "startDate", "Start date");
        BigDecimal amount = requireAmount(body, "amount", "Amount");
        LocalDate paymentDate = requireDate(body, "paymentDate", "Payment date");

        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                // 1. The member must exist and be active.
                User member = userDAO.findById(connection, userId);
                if (member == null) {
                    throw ApiException.notFound("Member");
                }
                if (!AppConfig.ROLE_MEMBER.equals(member.getRole())) {
                    throw ApiException.validation("Only members can hold subscriptions.");
                }
                if (!AppConfig.STATUS_ACTIVE.equals(member.getAccountStatus())) {
                    throw ApiException.validation("This member account is inactive. Reactivate it before renewing.");
                }
                // 2. The plan must exist and be active.
                MembershipPlan plan = planDAO.findById(connection, planId);
                if (plan == null) {
                    throw ApiException.validation("The selected plan does not exist.");
                }
                if (!plan.isActive()) {
                    throw ApiException.validation("The selected plan is not active.");
                }
                // 3. Inclusive end date.
                LocalDate endDate = DateUtil.subscriptionEndDate(startDate, plan.getDurationMonths());
                // 4. New subscription.  5. Its payment.
                long subscriptionId = subscriptionDAO.insert(connection, userId, planId,
                        startDate.toString(), endDate.toString());
                long paymentId = paymentDAO.insert(connection, userId, subscriptionId, amount,
                        paymentDate.toString());

                Subscription subscription = subscriptionDAO.findById(connection, subscriptionId);
                Payment payment = paymentDAO.findById(connection, paymentId);
                // 7. Commit.
                connection.commit();

                Map<String, Object> subscriptionJson = new LinkedHashMap<>();
                subscriptionJson.put("id", subscription.getId());
                subscriptionJson.put("userId", subscription.getUserId());
                subscriptionJson.put("planId", subscription.getPlanId());
                subscriptionJson.put("startDate", subscription.getStartDate());
                subscriptionJson.put("endDate", subscription.getEndDate());
                subscriptionJson.put("status", subscription.getStatus());

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("message", "Subscription renewed successfully");
                result.put("subscription", subscriptionJson);
                result.put("payment", ResponseMapper.paymentSummary(payment));
                JsonUtil.write(response, 201, result);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /** PUT /subscriptions/{id}/cancel — sets the stored status to CANCELLED. */
    @Override
    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 2 || !"cancel".equals(path[1])) {
            throw endpointNotFound();
        }
        long id = pathId(path[0], "Subscription");
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!subscriptionDAO.updateStatus(connection, id, "CANCELLED")) {
                throw ApiException.notFound("Subscription");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Subscription cancelled successfully");
        result.put("id", id);
        result.put("status", "CANCELLED");
        JsonUtil.write(response, 200, result);
    }
}
