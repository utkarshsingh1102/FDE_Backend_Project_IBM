package com.bookworm.bookstore.security;

import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.ProblemDetailFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 403 ProblemDetail {@code FORBIDDEN}. */
@Component
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final ProblemDetailFactory problems;

    public ProblemAccessDeniedHandler(ProblemDetailFactory problems) {
        this.problems = problems;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        problems.write(response, problems.create(ErrorCode.FORBIDDEN, "Access denied", request.getRequestURI()));
    }
}
