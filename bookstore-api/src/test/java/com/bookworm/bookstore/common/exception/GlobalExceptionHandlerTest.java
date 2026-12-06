package com.bookworm.bookstore.common.exception;

import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import com.bookworm.bookstore.support.MutableClock;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    record SampleRequest(@NotBlank String name, @Pattern(regexp = "^[1-9][0-9]{5}$",
            message = "must be a 6-digit Indian PIN code") String pincode) {
    }

    @RestController
    static class ThrowingController {
        @GetMapping("/t/not-found")
        void notFound() {
            throw NotFoundException.of("Book", 999);
        }

        @GetMapping("/t/conflict")
        void conflict() {
            throw new ConflictException(ErrorCode.DUPLICATE_REVIEW, "You have already reviewed this book");
        }

        @GetMapping("/t/business")
        void business() {
            throw new BusinessRuleException(ErrorCode.CANCELLATION_WINDOW_EXPIRED,
                    "Orders can only be cancelled within 48 hours of placement");
        }

        @GetMapping("/t/cross-field")
        void crossField() {
            throw new RequestValidationException(List.of(new FieldErrorResponse("card.cardNumber", "invalid")));
        }

        @GetMapping("/t/unauthorized")
        void unauthorized() {
            throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        @GetMapping("/t/lock")
        void lock() {
            throw new ObjectOptimisticLockingFailureException(Object.class, 1L);
        }

        @GetMapping("/t/integrity")
        void integrity() {
            throw new DataIntegrityViolationException("fk");
        }

        @GetMapping("/t/boom")
        void boom() {
            throw new IllegalStateException("secret internals");
        }

        @GetMapping("/t/param")
        String param(@RequestParam @Max(100) int size) {
            return "ok";
        }

        @PostMapping("/t/body")
        String body(@Valid @RequestBody SampleRequest request) {
            return "ok";
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ProblemDetailFactory factory = new ProblemDetailFactory(new MutableClock(), JsonMapper.builder().build());
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler(factory))
                .setValidator(validator)
                .build();
    }

    @Test
    void notFound() throws Exception {
        mockMvc.perform(get("/t/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://bookworm.example.com/problems/not-found"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Book 999 not found"))
                .andExpect(jsonPath("$.instance").value("/t/not-found"))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-07T04:30:00Z"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void conflictBusinessAndUnauthorized() throws Exception {
        mockMvc.perform(get("/t/conflict")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REVIEW"))
                .andExpect(jsonPath("$.type").value("https://bookworm.example.com/problems/duplicate-review"));
        mockMvc.perform(get("/t/business")).andExpect(status().is(422))
                .andExpect(jsonPath("$.title").value("Unprocessable Content"))
                .andExpect(jsonPath("$.code").value("CANCELLATION_WINDOW_EXPIRED"));
        mockMvc.perform(get("/t/unauthorized")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void persistenceExceptions() throws Exception {
        mockMvc.perform(get("/t/lock")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        mockMvc.perform(get("/t/integrity")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
    }

    @Test
    void unexpectedErrorHidesInternals() throws Exception {
        mockMvc.perform(get("/t/boom")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    @Test
    void bodyValidationListsFields() throws Exception {
        mockMvc.perform(post("/t/body").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"pincode\":\"012345\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'pincode')].message")
                        .value("must be a 6-digit Indian PIN code"));
    }

    @Test
    void crossFieldValidation() throws Exception {
        mockMvc.perform(get("/t/cross-field")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("card.cardNumber"));
    }

    @Test
    void malformedRequests() throws Exception {
        mockMvc.perform(post("/t/body").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(get("/t/param").param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(get("/t/param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void parameterConstraintViolation() throws Exception {
        mockMvc.perform(get("/t/param").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }
}
