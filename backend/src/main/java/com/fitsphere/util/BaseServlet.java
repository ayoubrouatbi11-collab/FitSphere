package com.fitsphere.util;

import com.fitsphere.config.AppConfig;
import com.fitsphere.model.User;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Base class of every API servlet.
 *
 * <p>Dispatches by HTTP method to {@code handleGet/Post/Put/Delete}, passing
 * the path segments after the servlet mapping (for {@code /api/users/15/status}
 * mapped on {@code /api/users/*} they are {@code ["15", "status"]}), and turns
 * every failure into the standard JSON error envelope.</p>
 *
 * <p>Authentication and role checks happen earlier, in {@code AuthFilter};
 * servlets only add ownership checks (a member acting on their own data).</p>
 */
public abstract class BaseServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Logger LOG = Logger.getLogger(BaseServlet.class.getName());
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE = Pattern.compile("^[0-9+() .-]{4,20}$");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        try {
            request.setCharacterEncoding("UTF-8");
            String[] path = pathSegments(request);
            String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase();
            switch (method) {
                case "GET":
                    handleGet(request, response, path);
                    break;
                case "POST":
                    handlePost(request, response, path);
                    break;
                case "PUT":
                    handlePut(request, response, path);
                    break;
                case "DELETE":
                    handleDelete(request, response, path);
                    break;
                default:
                    throw endpointNotFound();
            }
        } catch (ApiException e) {
            JsonUtil.writeError(response, e.getStatus(), e.getCode(), e.getMessage());
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Database error on " + request.getMethod() + " " + request.getRequestURI(), e);
            writeInternalError(response);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Unexpected error on " + request.getMethod() + " " + request.getRequestURI(), e);
            writeInternalError(response);
        }
    }

    private static void writeInternalError(HttpServletResponse response) throws IOException {
        ApiException internal = ApiException.internal();
        if (!response.isCommitted()) {
            JsonUtil.writeError(response, internal.getStatus(), internal.getCode(), internal.getMessage());
        }
    }

    protected void handleGet(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        throw endpointNotFound();
    }

    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        throw endpointNotFound();
    }

    protected void handlePut(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        throw endpointNotFound();
    }

    protected void handleDelete(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        throw endpointNotFound();
    }

    protected static ApiException endpointNotFound() {
        return ApiException.notFound("Endpoint");
    }

    // ------------------------------------------------------------------
    // Request helpers
    // ------------------------------------------------------------------

    private static String[] pathSegments(HttpServletRequest request) {
        String info = request.getPathInfo();
        if (info == null || info.isEmpty() || "/".equals(info)) {
            return new String[0];
        }
        List<String> segments = new ArrayList<>();
        for (String part : info.split("/")) {
            if (!part.isEmpty()) {
                segments.add(part);
            }
        }
        return segments.toArray(new String[0]);
    }

    /** The authenticated user attached by AuthFilter (never null on protected routes). */
    protected static User currentUser(HttpServletRequest request) {
        Object user = request.getAttribute(AppConfig.REQUEST_USER);
        if (user instanceof User) {
            return (User) user;
        }
        throw ApiException.authenticationRequired();
    }

    /** The authenticated user, or null for an anonymous visitor (public routes). */
    protected static User optionalUser(HttpServletRequest request) {
        Object user = request.getAttribute(AppConfig.REQUEST_USER);
        return user instanceof User ? (User) user : null;
    }

    protected static boolean isAdmin(User user) {
        return user != null && AppConfig.ROLE_ADMIN.equals(user.getRole());
    }

    /** Parses a positive numeric id from the path, or answers 404. */
    protected static long pathId(String segment, String what) {
        try {
            long id = Long.parseLong(segment);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException e) {
            // fall through
        }
        throw ApiException.notFound(what);
    }

    // ------------------------------------------------------------------
    // Body validation helpers. Each throws 400 VALIDATION_ERROR naming the field.
    // ------------------------------------------------------------------

    private static JsonPrimitive primitive(JsonObject body, String key) {
        JsonElement element = body.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive()) {
            return new JsonPrimitive(""); // objects/arrays are never valid field values
        }
        return element.getAsJsonPrimitive();
    }

    protected static String requireString(JsonObject body, String key, String label, int maxLength) {
        String value = optionalString(body, key, label, maxLength);
        if (value == null) {
            throw ApiException.validation(label + " is required.");
        }
        return value;
    }

    /** Returns the trimmed text, or null when the field is absent or blank. */
    protected static String optionalString(JsonObject body, String key, String label, int maxLength) {
        JsonPrimitive p = primitive(body, key);
        if (p == null) {
            return null;
        }
        if (!p.isString()) {
            throw ApiException.validation(label + " must be text.");
        }
        String value = p.getAsString().trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw ApiException.validation(label + " must be at most " + maxLength + " characters.");
        }
        return value;
    }

    /** Returns the raw (untrimmed) string, or null when absent. Used for passwords. */
    protected static String rawString(JsonObject body, String key) {
        JsonPrimitive p = primitive(body, key);
        return (p == null || !p.isString()) ? null : p.getAsString();
    }

    protected static String requireEmail(JsonObject body, String key, String label) {
        String email = requireString(body, key, label, 150).toLowerCase();
        if (!EMAIL.matcher(email).matches()) {
            throw ApiException.validation(label + " is not a valid email address.");
        }
        return email;
    }

    protected static String optionalEmail(JsonObject body, String key, String label) {
        String email = optionalString(body, key, label, 150);
        if (email == null) {
            return null;
        }
        email = email.toLowerCase();
        if (!EMAIL.matcher(email).matches()) {
            throw ApiException.validation(label + " is not a valid email address.");
        }
        return email;
    }

    protected static String optionalPhone(JsonObject body, String key) {
        String phone = optionalString(body, key, "Phone", 20);
        if (phone != null && !PHONE.matcher(phone).matches()) {
            throw ApiException.validation("Phone must contain only digits, spaces, +, -, ( ).");
        }
        return phone;
    }

    protected static String requirePhone(JsonObject body, String key) {
        String phone = optionalPhone(body, key);
        if (phone == null) {
            throw ApiException.validation("Phone is required.");
        }
        return phone;
    }

    protected static String requirePassword(JsonObject body, String key, String label) {
        String violation = PasswordUtil.policyViolation(rawString(body, key));
        if (violation != null) {
            throw ApiException.validation(label + " " + violation);
        }
        return rawString(body, key);
    }

    protected static long requireId(JsonObject body, String key, String label) {
        JsonPrimitive p = primitive(body, key);
        if (p == null) {
            throw ApiException.validation(label + " is required.");
        }
        try {
            BigDecimal number = new BigDecimal(p.getAsString().trim());
            long value = number.longValueExact();
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException | ArithmeticException e) {
            // fall through
        }
        throw ApiException.validation(label + " is not valid.");
    }

    protected static int requirePositiveInt(JsonObject body, String key, String label) {
        JsonPrimitive p = primitive(body, key);
        if (p == null) {
            throw ApiException.validation(label + " is required.");
        }
        try {
            int value = new BigDecimal(p.getAsString().trim()).intValueExact();
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException | ArithmeticException e) {
            throw ApiException.validation(label + " must be a whole number.");
        }
        throw ApiException.validation(label + " must be greater than zero.");
    }

    /** A non-negative amount with two decimals. */
    protected static BigDecimal requireAmount(JsonObject body, String key, String label) {
        JsonPrimitive p = primitive(body, key);
        if (p == null || p.getAsString().trim().isEmpty()) {
            throw ApiException.validation(label + " is required.");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(p.getAsString().trim());
        } catch (NumberFormatException e) {
            throw ApiException.validation(label + " must be a number.");
        }
        if (amount.signum() < 0) {
            throw ApiException.validation(label + " must not be negative.");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw ApiException.validation(label + " is too large.");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    protected static LocalDate requireDate(JsonObject body, String key, String label) {
        LocalDate date = DateUtil.parseDate(rawString(body, key));
        if (date == null) {
            throw ApiException.validation(label + " must be a valid date (YYYY-MM-DD).");
        }
        return date;
    }

    protected static LocalTime requireTime(JsonObject body, String key, String label) {
        LocalTime time = DateUtil.parseTime(rawString(body, key));
        if (time == null) {
            throw ApiException.validation(label + " must be a valid time (HH:mm:ss).");
        }
        return time;
    }

    protected static boolean requireBoolean(JsonObject body, String key, String label) {
        JsonPrimitive p = primitive(body, key);
        if (p != null) {
            if (p.isBoolean()) {
                return p.getAsBoolean();
            }
            String text = p.getAsString();
            if ("true".equalsIgnoreCase(text)) {
                return true;
            }
            if ("false".equalsIgnoreCase(text)) {
                return false;
            }
        }
        throw ApiException.validation(label + " must be true or false.");
    }

    /** Reads an upper-cased value restricted to {@code allowed}. */
    protected static String requireOneOf(JsonObject body, String key, String label, String... allowed) {
        String value = rawString(body, key);
        if (value != null) {
            String upper = value.trim().toUpperCase();
            for (String option : allowed) {
                if (option.equals(upper)) {
                    return upper;
                }
            }
        }
        throw ApiException.validation(label + " must be one of: " + String.join(", ", allowed) + ".");
    }
}
