package com.fitsphere.filter;

import com.fitsphere.config.AppConfig;
import com.fitsphere.config.DatabaseConnection;
import com.fitsphere.dao.UserDAO;
import com.fitsphere.model.User;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.JsonUtil;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Session validation and role authorization for every {@code /api/*} request.
 *
 * <p>The rules below are the Authorization Matrix of docs/API_CONTRACT.md
 * (section 13). The user is always resolved from the server-side
 * {@link HttpSession} and re-read from the database, so a deactivated account
 * loses access immediately; nothing sent by the browser is trusted.</p>
 *
 * <p>On success the authenticated {@link User} is exposed to servlets as the
 * request attribute {@link AppConfig#REQUEST_USER}.</p>
 */
public class AuthFilter implements Filter {

    private static final Logger LOG = Logger.getLogger(AuthFilter.class.getName());

    /** Access levels a route can require. */
    private enum Access { PUBLIC, AUTHENTICATED, MEMBER, ADMIN, UNKNOWN }

    private final UserDAO userDAO = new UserDAO();

    @Override
    public void init(FilterConfig filterConfig) {
        // no configuration
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        try {
            Access required = requiredAccess(request.getMethod(), apiPath(request));
            if (required == Access.UNKNOWN) {
                throw ApiException.notFound("Endpoint");
            }

            User user = resolveSessionUser(request);
            if (user != null) {
                request.setAttribute(AppConfig.REQUEST_USER, user);
            }

            if (required != Access.PUBLIC) {
                if (user == null) {
                    throw ApiException.authenticationRequired();
                }
                if (required == Access.ADMIN && !AppConfig.ROLE_ADMIN.equals(user.getRole())) {
                    throw ApiException.accessDenied("Administrator access required.");
                }
                if (required == Access.MEMBER && !AppConfig.ROLE_MEMBER.equals(user.getRole())) {
                    throw ApiException.accessDenied("This resource is available to members only.");
                }
            }
        } catch (ApiException e) {
            JsonUtil.writeError(response, e.getStatus(), e.getCode(), e.getMessage());
            return;
        } catch (SQLException | RuntimeException e) {
            LOG.log(Level.SEVERE, "Authorization check failed for " + request.getRequestURI(), e);
            ApiException internal = ApiException.internal();
            JsonUtil.writeError(response, internal.getStatus(), internal.getCode(), internal.getMessage());
            return;
        }
        chain.doFilter(req, res);
    }

    @Override
    public void destroy() {
        // nothing to release
    }

    /** Request path relative to the API root: "/users/15/status" for ".../api/users/15/status". */
    private static String apiPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        String path = (context != null && !context.isEmpty() && uri.startsWith(context))
                ? uri.substring(context.length()) : uri;
        int semicolon = path.indexOf(';');
        if (semicolon >= 0) {
            path = path.substring(0, semicolon);
        }
        if (path.startsWith("/api")) {
            path = path.substring(4);
        }
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path.isEmpty() ? "/" : path;
    }

    /** Loads the active user behind the session, or returns null for an anonymous request. */
    private User resolveSessionUser(HttpServletRequest request) throws SQLException {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object userId = session.getAttribute(AppConfig.SESSION_USER_ID);
        if (!(userId instanceof Long)) {
            return null;
        }
        User user;
        try (Connection connection = DatabaseConnection.getConnection()) {
            user = userDAO.findById(connection, (Long) userId);
        }
        if (user == null || !AppConfig.STATUS_ACTIVE.equals(user.getAccountStatus())) {
            session.invalidate(); // deleted or deactivated since login
            return null;
        }
        return user;
    }

    /** The Authorization Matrix. {@code path} starts with "/" and has no trailing slash. */
    private static Access requiredAccess(String httpMethod, String path) {
        String method = httpMethod == null ? "" : httpMethod.toUpperCase();
        String[] p = path.split("/"); // p[0] is "", p[1] is the resource
        if (p.length < 2) {
            return Access.UNKNOWN;
        }
        int depth = p.length - 1; // number of segments
        boolean get = "GET".equals(method);

        switch (p[1]) {
            case "auth":
                if (depth == 2 && "login".equals(p[2])) {
                    return Access.PUBLIC;
                }
                return Access.AUTHENTICATED; // /auth/me, /auth/logout

            case "users":
                if (depth >= 2 && "me".equals(p[2])) {
                    return Access.MEMBER; // /users/me, /users/me/password
                }
                return Access.ADMIN;

            case "trainers":
            case "plans":
                return (get && depth <= 2) ? Access.PUBLIC : Access.ADMIN;

            case "subscriptions":
                if (depth == 2 && "my".equals(p[2])) {
                    return Access.MEMBER;
                }
                if (get && depth == 2) {
                    return Access.AUTHENTICATED; // /subscriptions/{id}: admin or owner (checked in servlet)
                }
                return Access.ADMIN;

            case "payments":
                return Access.ADMIN;

            case "classes":
                return (get && depth <= 2) ? Access.PUBLIC : Access.ADMIN;

            case "bookings":
                if (depth == 1) {
                    return get ? Access.ADMIN : Access.MEMBER; // GET list (admin), POST book (member)
                }
                if (depth == 2 && "my".equals(p[2])) {
                    return Access.MEMBER;
                }
                return Access.AUTHENTICATED; // /bookings/{id}/cancel: owner or admin (checked in servlet)

            case "assistant":
                return (depth == 2 && "chat".equals(p[2])) ? Access.MEMBER : Access.UNKNOWN;

            default:
                return Access.UNKNOWN;
        }
    }
}
