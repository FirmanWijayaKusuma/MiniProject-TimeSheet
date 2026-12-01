package com.eksad.timesheet.security;

import com.eksad.timesheet.api.error.ApiErrorWriter;
import com.eksad.timesheet.persistence.entity.UserEntity;
import com.eksad.timesheet.persistence.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public final class ActiveAccountFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;
    private final ApiErrorWriter apiErrorWriter;

    public ActiveAccountFilter(UserRepository userRepository, ApiErrorWriter apiErrorWriter) {
        this.userRepository = userRepository;
        this.apiErrorWriter = apiErrorWriter;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof TimesheetUserPrincipal principal) {
            UserEntity user = userRepository.findById(principal.getId())
                    .filter(UserEntity::isActive)
                    .orElse(null);
            if (user == null) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                apiErrorWriter.write(response, HttpStatus.UNAUTHORIZED, "Autentikasi diperlukan.");
                return;
            }

            TimesheetUserPrincipal refreshedPrincipal = TimesheetUserPrincipal.from(user);
            UsernamePasswordAuthenticationToken refreshedAuthentication = UsernamePasswordAuthenticationToken.authenticated(
                    refreshedPrincipal,
                    null,
                    refreshedPrincipal.getAuthorities()
            );
            refreshedAuthentication.setDetails(authentication.getDetails());
            SecurityContextHolder.getContext().setAuthentication(refreshedAuthentication);
        }

        filterChain.doFilter(request, response);
    }
}
