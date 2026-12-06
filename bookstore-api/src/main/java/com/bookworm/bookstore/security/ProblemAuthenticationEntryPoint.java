package com.bookworm.bookstore.security;

import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.ProblemDetailFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 401 ProblemDetail: {@code TOKEN_REVOKED} when the JWT's jti was revoked, else {@code UNAUTHORIZED}. */
@Component
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ProblemDetailFactory problems;

    public ProblemAuthenticationEntryPoint(ProblemDetailFactory problems) {
        this.problems = problems;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        boolean revoked = isRevoked(authException);
        boolean badToken = authException instanceof OAuth2AuthenticationException;
        ErrorCode code = revoked ? ErrorCode.TOKEN_REVOKED : ErrorCode.UNAUTHORIZED;
        String detail = revoked ? "Token has been revoked"
                : badToken ? "Invalid or expired bearer token" : "Full authentication is required";
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, badToken ? "Bearer error=\"invalid_token\"" : "Bearer");
        problems.write(response, problems.create(code, detail, request.getRequestURI()));
    }

    static boolean isRevoked(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof JwtValidationException jve && jve.getErrors().stream()
                    .anyMatch(e -> RevokedTokenValidator.REVOKED_DESCRIPTION.equals(e.getDescription()))) {
                return true;
            }
            if (t instanceof OAuth2AuthenticationException oae && oae.getError() != null
                    && RevokedTokenValidator.REVOKED_DESCRIPTION.equals(oae.getError().getDescription())) {
                return true;
            }
            if (t.getMessage() != null && t.getMessage().contains(RevokedTokenValidator.REVOKED_DESCRIPTION)) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }
}
