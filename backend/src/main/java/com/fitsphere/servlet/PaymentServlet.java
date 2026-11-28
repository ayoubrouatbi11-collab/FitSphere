package com.fitsphere.servlet;

import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.PaymentDAO;
import com.fitsphere.model.Payment;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.ResponseMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Payment audit endpoints (docs/API_CONTRACT.md section 9), mapped on /api/payments/*.
 * Administrator only and read-only: GET /payments, GET /payments/{id},
 * GET /payments/subscription/{subscriptionId}.
 *
 * <p>There is deliberately no POST: payments are created exclusively inside
 * member creation (POST /users) and renewal (POST /subscriptions).</p>
 */
public class PaymentServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    private final transient PaymentDAO paymentDAO = new PaymentDAO();

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (path.length == 0) {
                List<Payment> payments = paymentDAO.findAll(connection);
                JsonUtil.write(response, 200, ResponseMapper.list(payments, ResponseMapper::payment));
            } else if (path.length == 1) {
                Payment payment = paymentDAO.findById(connection, pathId(path[0], "Payment"));
                if (payment == null) {
                    throw ApiException.notFound("Payment");
                }
                JsonUtil.write(response, 200, ResponseMapper.payment(payment));
            } else if (path.length == 2 && "subscription".equals(path[0])) {
                Payment payment = paymentDAO.findBySubscriptionId(connection, pathId(path[1], "Payment"));
                if (payment == null) {
                    throw ApiException.notFound("Payment");
                }
                JsonUtil.write(response, 200, ResponseMapper.payment(payment));
            } else {
                throw endpointNotFound();
            }
        }
    }
}
