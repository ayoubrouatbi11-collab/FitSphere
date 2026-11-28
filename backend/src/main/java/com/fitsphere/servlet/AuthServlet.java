package com.fitsphere.servlet;

import com.fitsphere.config.AppConfig;
import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.UserDAO;
import com.fitsphere.model.User;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.PasswordUtil;
import com.fitsphere.util.ResponseMapper;
import com.google.gson.JsonObject;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Authentication endpoints (docs/API_CONTRACT.md section 3), mapped on /api/auth/*:
 * POST /auth/login, GET /auth/me, POST /auth/logout.
 */
public class AuthServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;

    /** A valid BCrypt hash of a random value, compared against when the email is unknown. */
    private static final String DUMMY_HASH = "$2a$10$Ar0XFb4yweO8F.D6KsJlU.Kz75zw1uLhEssNWSG9MKnboQpOw5vmy";

    private final transient UserDAO userDAO = new UserDAO();

    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1 && "login".equals(path[0])) {
            login(request, response);
        } else if (path.length == 1 && "logout".equals(path[0])) {
            logout(request, response);
        } else {
            throw endpointNotFound();
        }
    }

    @Override
    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length == 1 && "me".equals(path[0])) {
            JsonUtil.write(response, 200, ResponseMapper.user(currentUser(request)));
        } else {
            throw endpointNotFound();
        }
    }

    private void login(HttpServletRequest request, HttpServletResponse response) throws IOException, SQLException {
        JsonObject body = JsonUtil.readObject(request);
        String email = optionalString(body, "email", "Email", 150);
        String password = rawString(body, "password");
        if (email == null || password == null || password.isEmpty()) {
            throw ApiException.validation("Email and password are required.");
        }

        User user;
        try (Connection connection = DatabaseConnection.getConnection()) {
            user = userDAO.findByEmail(connection, email.toLowerCase());
        }
        // Always run one BCrypt comparison so the response time does not reveal
        // whether the email is registered.
        boolean passwordMatches = PasswordUtil.verify(password, user != null ? user.getPassword() : DUMMY_HASH);
        if (user == null || !passwordMatches || !AppConfig.STATUS_ACTIVE.equals(user.getAccountStatus())) {
            throw ApiException.invalidCredentials();
        }

        // Start from a fresh session id to prevent session fixation.
        HttpSession existing = request.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
        HttpSession session = request.getSession(true);
        session.setAttribute(AppConfig.SESSION_USER_ID, user.getId());
        session.setAttribute(AppConfig.SESSION_ROLE, user.getRole());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Login successful");
        result.put("user", ResponseMapper.user(user));
        JsonUtil.write(response, 200, result);
    }

    private void logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        Cookie expired = new Cookie("JSESSIONID", "");
        expired.setPath("/");
        expired.setMaxAge(0);
        expired.setHttpOnly(true);
        response.addCookie(expired);
        JsonUtil.noContent(response);
    }
}
