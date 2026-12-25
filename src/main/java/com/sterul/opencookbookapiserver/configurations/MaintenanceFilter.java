package com.sterul.opencookbookapiserver.configurations;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.sterul.opencookbookapiserver.controllers.errors.ApiErrorWriter;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.services.instance.Maintenance;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Refuses the API during maintenance. The admin panel's files and the health check need no data. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MaintenanceFilter extends OncePerRequestFilter {

    private final Maintenance maintenance;
    private final ApiErrorWriter errorWriter;

    public MaintenanceFilter(Maintenance maintenance, ApiErrorWriter errorWriter) {
        this.maintenance = maintenance;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!maintenance.tryEnter()) {
            errorWriter.write(response, ApiErrorCode.TEMPORARILY_UNAVAILABLE);
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            maintenance.leave();
        }
    }
}
