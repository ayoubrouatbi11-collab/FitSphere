package com.fitsphere.filter;

import com.fitsphere.config.AppConfig;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

/**
 * CORS for the decoupled React frontend (docs/API_CONTRACT.md section 2.5).
 *
 * <p>Allowed origins come from CORS_ALLOWED_ORIGINS (default
 * http://localhost:3000). The wildcard "*" is never used because requests
 * carry the session cookie. OPTIONS preflight requests are answered here with
 * 200 and an empty body and never reach AuthFilter or the servlets.</p>
 */
public class CorsFilter implements Filter {

    private List<String> allowedOrigins;

    @Override
    public void init(FilterConfig filterConfig) {
        allowedOrigins = AppConfig.allowedOrigins();
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String origin = request.getHeader("Origin");
        if (origin != null && allowedOrigins != null && allowedOrigins.contains(origin)) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Access-Control-Allow-Credentials", "true");
            response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            response.setHeader("Access-Control-Allow-Headers", "Content-Type, Accept");
            response.setHeader("Access-Control-Max-Age", "3600");
            response.setHeader("Vary", "Origin");
        }

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }
        chain.doFilter(req, res);
    }

    @Override
    public void destroy() {
        // nothing to release
    }
}
