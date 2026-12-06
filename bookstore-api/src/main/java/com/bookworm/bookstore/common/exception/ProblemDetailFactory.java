package com.bookworm.bookstore.common.exception;

import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the Book Worm RFC 7807 body: {@code type = https://bookworm.example.com/problems/<code-kebab>},
 * {@code title} = HTTP reason phrase, {@code detail}, {@code instance} = request URI and the extension
 * properties {@code code}, {@code timestamp} and (validation only) {@code errors}.
 */
@Component
public class ProblemDetailFactory {

    public static final String TYPE_BASE = "https://bookworm.example.com/problems/";

    private final Clock clock;
    private final JsonMapper jsonMapper;

    public ProblemDetailFactory(Clock clock, JsonMapper jsonMapper) {
        this.clock = clock;
        this.jsonMapper = jsonMapper;
    }

    public ProblemDetail create(HttpStatusCode status, String code, String detail, String instance,
                                List<FieldErrorResponse> errors) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        HttpStatus resolved = HttpStatus.resolve(status.value());
        pd.setTitle(resolved != null ? resolved.getReasonPhrase() : "Error");
        pd.setType(URI.create(TYPE_BASE + ErrorCode.toSlug(code)));
        if (instance != null) {
            pd.setInstance(URI.create(instance));
        }
        pd.setProperty("code", code);
        pd.setProperty("timestamp", Instant.now(clock));
        if (errors != null && !errors.isEmpty()) {
            pd.setProperty("errors", List.copyOf(errors));
        }
        return pd;
    }

    public ProblemDetail create(ErrorCode code, String detail, String instance) {
        return create(code.status(), code.name(), detail, instance, null);
    }

    public ProblemDetail create(ApiException ex, String instance) {
        return create(ex.getStatus(), ex.getCode().name(), ex.getMessage(), instance, ex.getErrors());
    }

    /** Flat JSON view (standard members + extension properties) used when writing outside Spring MVC. */
    public Map<String, Object> toMap(ProblemDetail pd) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", pd.getType() != null ? pd.getType().toString() : "about:blank");
        map.put("title", pd.getTitle());
        map.put("status", pd.getStatus());
        map.put("detail", pd.getDetail());
        map.put("instance", pd.getInstance() != null ? pd.getInstance().toString() : null);
        if (pd.getProperties() != null) {
            pd.getProperties().forEach((k, v) -> map.put(k, v instanceof Instant i ? i.toString() : v));
        }
        return map;
    }

    /** Writes a problem response directly (security entry point / access-denied handler). */
    public void write(HttpServletResponse response, ProblemDetail pd) throws IOException {
        response.setStatus(pd.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(toMap(pd)));
        response.getWriter().flush();
    }
}
