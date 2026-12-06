package com.bookworm.bookstore.review.web;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.support.TestUsers;
import com.bookworm.bookstore.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static com.bookworm.bookstore.support.AuthSupport.asAdmin;
import static com.bookworm.bookstore.support.AuthSupport.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-REV-01. */
@IntegrationTest
class ReviewControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired BookRepository bookRepository;
    @Autowired UserRepository userRepository;

    private Book book(String slug) {
        return bookRepository.findAll().stream().filter(b -> slug.equals(b.getSlug())).findFirst().orElseThrow();
    }

    private static String review(int rating, String comment) {
        return comment == null ? "{\"rating\":%d}".formatted(rating)
                : "{\"rating\":%d,\"comment\":\"%s\"}".formatted(rating, comment);
    }

    private long createReview(String token, Long bookId, int rating, String comment) throws Exception {
        String json = mockMvc.perform(post("/api/v1/books/" + bookId + "/reviews").with(bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(review(rating, comment)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void guestListsSeedReviewWithVerifiedPurchase() throws Exception {
        Book joy = book(SeedData.JOY_OF_MINIMALISM_SLUG);
        mockMvc.perform(get("/api/v1/books/" + joy.getId() + "/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.reviewerName=='Riya S.')].verifiedPurchase").value(true))
                .andExpect(jsonPath("$.content[?(@.reviewerName=='Riya S.')].mine").value(false))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    void listForUnknownBookIs404() throws Exception {
        mockMvc.perform(get("/api/v1/books/999999/reviews"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void membersOnlyBookReviewsAreHiddenFromGuests() throws Exception {
        Book members = book(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        mockMvc.perform(get("/api/v1/books/" + members.getId() + "/reviews")).andExpect(status().isNotFound());
    }

    @Test
    void createUpdatesRatingIncrementallyAndDeleteRestoresIt() throws Exception {
        Book before = book(SeedData.JOY_OF_MINIMALISM_SLUG);
        BigDecimal avg = before.getRatingAverage();
        int count = before.getRatingCount();
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());

        long id = createReview(u.token(), before.getId(), 1, "  Not for me  ");
        Book after = book(SeedData.JOY_OF_MINIMALISM_SLUG);
        BigDecimal expected = avg.multiply(BigDecimal.valueOf(count)).add(BigDecimal.ONE)
                .divide(BigDecimal.valueOf(count + 1L), 2, java.math.RoundingMode.HALF_UP);
        assertThat(after.getRatingCount()).isEqualTo(count + 1);
        assertThat(after.getRatingAverage()).isEqualByComparingTo(expected);
        if (count == 96 && avg.compareTo(new BigDecimal("4.80")) == 0) {
            assertThat(after.getRatingAverage()).isEqualByComparingTo("4.76");
        }

        mockMvc.perform(delete("/api/v1/reviews/" + id).with(bearer(u.token()))).andExpect(status().isNoContent());
        Book restored = book(SeedData.JOY_OF_MINIMALISM_SLUG);
        assertThat(restored.getRatingCount()).isEqualTo(count);
        assertThat(restored.getRatingAverage()).isEqualByComparingTo(avg);
    }

    @Test
    void createReturnsReviewShapeAndTrimsComment() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(4, "  Great read  ")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.bookId").value(b.getId()))
                .andExpect(jsonPath("$.reviewerName").value("Test U."))
                .andExpect(jsonPath("$.comment").value("Great read"))
                .andExpect(jsonPath("$.verifiedPurchase").value(false))
                .andExpect(jsonPath("$.mine").value(true));
    }

    @Test
    void blankCommentBecomesNull() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(3, "   ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comment").doesNotExist());
    }

    @Test
    void seedReviewerCannotReviewJoyTwice() throws Exception {
        Book joy = book(SeedData.JOY_OF_MINIMALISM_SLUG);
        Long readerId = userRepository.findByEmailIgnoreCase(SeedData.READER_EMAIL).orElseThrow().getId();
        mockMvc.perform(post("/api/v1/books/" + joy.getId() + "/reviews")
                        .with(com.bookworm.bookstore.support.AuthSupport.asCustomer(readerId))
                        .contentType(MediaType.APPLICATION_JSON).content(review(4, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REVIEW"));
    }

    @Test
    void duplicateReviewIs409() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        createReview(u.token(), b.getId(), 5, null);
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(4, null)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("DUPLICATE_REVIEW"));
    }

    @Test
    void invalidRatingOrLongCommentIs400() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(6, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='rating')]").isNotEmpty());
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(5, "x".repeat(101))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field=='comment')]").isNotEmpty());
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"hi\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void guestCannotPost() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        mockMvc.perform(post("/api/v1/books/" + b.getId() + "/reviews").contentType(MediaType.APPLICATION_JSON)
                        .content(review(5, null)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void editOwnReviewRecalculatesAndOthersGet404() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        int count = b.getRatingCount();
        BigDecimal avg = b.getRatingAverage();
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        TestUsers.RegisteredUser other = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        long id = createReview(u.token(), b.getId(), 1, null);

        mockMvc.perform(put("/api/v1/reviews/" + id).with(bearer(other.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(5, null)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/reviews/" + id).with(bearer(other.token()))).andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/reviews/" + id).with(bearer(u.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review(5, "Changed my mind")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment").value("Changed my mind"));
        Book after = book(SeedData.ART_OF_FOCUS_SLUG);
        BigDecimal expected = avg.multiply(BigDecimal.valueOf(count)).add(BigDecimal.valueOf(5))
                .divide(BigDecimal.valueOf(count + 1L), 2, java.math.RoundingMode.HALF_UP);
        assertThat(after.getRatingCount()).isEqualTo(count + 1);
        assertThat(after.getRatingAverage()).isEqualByComparingTo(expected);

        mockMvc.perform(delete("/api/v1/reviews/" + id).with(bearer(u.token()))).andExpect(status().isNoContent());
    }

    @Test
    void adminCanDeleteAnyReview() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        long id = createReview(u.token(), b.getId(), 3, null);
        Long adminId = userRepository.findByEmailIgnoreCase(SeedData.ADMIN_EMAIL).orElseThrow().getId();
        mockMvc.perform(delete("/api/v1/reviews/" + id).with(asAdmin(adminId))).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/reviews/" + id).with(asAdmin(adminId))).andExpect(status().isNotFound());
    }
}
