package com.bookworm.bookstore.cart;

import com.bookworm.bookstore.order.ShopFixtures;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CRT-01 (cart) and IT-CRT-02 (buy again). */
@IntegrationTest
@Transactional
class CartControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ShopFixtures fixtures;
    @Autowired OrderRepository orderRepository;

    Long userId;
    Long joy;
    Long focus;
    Long vanishing;

    @BeforeEach
    void setUp() {
        userId = fixtures.newCustomer(0);
        joy = fixtures.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        focus = fixtures.bookId(SeedData.ART_OF_FOCUS_SLUG);
        vanishing = fixtures.bookId(SeedData.VANISHING_HOUSE_SLUG);
    }

    private ResultActions add(Long bookId, int quantity) throws Exception {
        return mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + bookId + ",\"quantity\":" + quantity + "}"));
    }

    @Test
    void newUserHasEmptyCart() throws Exception {
        mockMvc.perform(get("/api/v1/cart").with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.totalQuantity").value(0))
                .andExpect(jsonPath("$.summary.subtotal").value(0.00))
                .andExpect(jsonPath("$.summary.totalAmount").value(0.00))
                .andExpect(jsonPath("$.updatedAt").doesNotExist());
        mockMvc.perform(get("/api/v1/cart/count").with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(0));
    }

    @Test
    void addJoyAndFocusGivesAcceptanceSummary() throws Exception {
        add(joy, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.summary.deliveryCharge").value(50.00))   // REGIONAL, below 499
                .andExpect(jsonPath("$.summary.amountToFreeDelivery").value(350.00));
        add(focus, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].bookId", contains(joy.intValue(), focus.intValue())))
                .andExpect(jsonPath("$.items[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.items[0].authorName").value("Daniel Reed"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(149.00))
                .andExpect(jsonPath("$.items[0].lineTotal").value(149.00))
                .andExpect(jsonPath("$.items[0].inStock").value(true))
                .andExpect(jsonPath("$.items[0].format").value("PAPERBACK"))
                .andExpect(jsonPath("$.totalQuantity").value(2))
                .andExpect(jsonPath("$.summary.itemCount").value(2))
                .andExpect(jsonPath("$.summary.subtotal").value(548.00))
                .andExpect(jsonPath("$.summary.taxAmount").value(27.40))
                .andExpect(jsonPath("$.summary.deliveryCharge").value(0.00))
                .andExpect(jsonPath("$.summary.freeDeliveryApplied").value(true))
                .andExpect(jsonPath("$.summary.totalAmount").value(575.40))
                .andExpect(jsonPath("$.summary.couponCode").doesNotExist());
        mockMvc.perform(get("/api/v1/cart/count").with(asCustomer(userId)))
                .andExpect(jsonPath("$.totalQuantity").value(2));
    }

    @Test
    void addingExistingBookIncrementsQuantity() throws Exception {
        add(joy, 2).andExpect(status().isOk());
        add(joy, 3).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(5))
                .andExpect(jsonPath("$.items[0].lineTotal").value(745.00));
    }

    @Test
    void quantityDefaultsToOne() throws Exception {
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + joy + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(1));
    }

    @Test
    void updateRemoveAndClear() throws Exception {
        add(joy, 1);
        add(focus, 1);
        mockMvc.perform(put("/api/v1/cart/items/" + joy).with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.totalQuantity").value(4));
        mockMvc.perform(delete("/api/v1/cart/items/" + focus).with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalQuantity").value(3));
        mockMvc.perform(delete("/api/v1/cart/items/" + focus).with(asCustomer(userId)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(delete("/api/v1/cart").with(asCustomer(userId)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/cart/count").with(asCustomer(userId)))
                .andExpect(jsonPath("$.totalQuantity").value(0));
        // re-adding a removed book works (no unique-constraint clash)
        add(focus, 1).andExpect(status().isOk()).andExpect(jsonPath("$.totalQuantity").value(1));
    }

    @Test
    void eleventhUnitIsRejected() throws Exception {
        add(joy, 10).andExpect(status().isOk());
        add(joy, 1).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("QUANTITY_LIMIT_EXCEEDED"));
        mockMvc.perform(put("/api/v1/cart/items/" + joy).with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":11}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("QUANTITY_LIMIT_EXCEEDED"));
    }

    @Test
    void ebookLimitedToOne() throws Exception {
        add(vanishing, 2).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("QUANTITY_LIMIT_EXCEEDED"));
        add(vanishing, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.deliveryCharge").value(0.00))
                .andExpect(jsonPath("$.summary.totalAmount").value(103.95));
    }

    @Test
    void validationAndNotFound() throws Exception {
        add(999_999L, 1).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        add(joy, 0).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("bookId"));
        mockMvc.perform(put("/api/v1/cart/items/" + joy).with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void membersOnlyBookVisibleToCustomers() throws Exception {
        Long collectors = fixtures.bookId(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        add(collectors, 1).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].bookId").value(collectors));
    }

    @Test
    void inactiveBookStaysInCartAsNotInStock() throws Exception {
        add(joy, 1).andExpect(status().isOk());
        fixtures.setActive(joy, false);
        mockMvc.perform(get("/api/v1/cart").with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].inStock").value(false))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(0));
    }

    @Test
    void guestGets401() throws Exception {
        mockMvc.perform(get("/api/v1/cart")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post("/api/v1/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + joy + "}"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ IT-CRT-02 buy again

    private Long readerWithEmptyCart() throws Exception {
        Long readerId = fixtures.userId(SeedData.READER_EMAIL);
        mockMvc.perform(delete("/api/v1/cart").with(asCustomer(readerId))).andExpect(status().isNoContent());
        return readerId;
    }

    private Long readerOrderId() {
        return orderRepository.findAll().stream()
                .filter(o -> SeedData.READER_ORDER_NUMBER.equals(o.getOrderNumber()))
                .findFirst().orElseThrow().getId();
    }

    @Test
    void buyAgainAddsSeedOrderItems() throws Exception {
        Long readerId = readerWithEmptyCart();
        mockMvc.perform(post("/api/v1/orders/" + readerOrderId() + "/buy-again").with(asCustomer(readerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addedBookIds", contains(joy.intValue())))
                .andExpect(jsonPath("$.skipped", hasSize(0)))
                .andExpect(jsonPath("$.cart.items[0].bookId").value(joy))
                .andExpect(jsonPath("$.cart.items[0].quantity").value(1))
                .andExpect(jsonPath("$.cart.totalQuantity").value(1));
    }

    @Test
    void buyAgainOnOtherUsersOrderIs404() throws Exception {
        mockMvc.perform(post("/api/v1/orders/" + readerOrderId() + "/buy-again").with(asCustomer(userId)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void buyAgainSkipsInactiveBook() throws Exception {
        Long readerId = readerWithEmptyCart();
        fixtures.setActive(joy, false);
        mockMvc.perform(post("/api/v1/orders/" + readerOrderId() + "/buy-again").with(asCustomer(readerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addedBookIds", hasSize(0)))
                .andExpect(jsonPath("$.skipped[0].bookId").value(joy))
                .andExpect(jsonPath("$.skipped[0].reason").value("UNAVAILABLE"));
    }

    @Test
    void buyAgainCapsAtLimit() throws Exception {
        Long readerId = readerWithEmptyCart();
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(readerId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + joy + ",\"quantity\":10}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/orders/" + readerOrderId() + "/buy-again").with(asCustomer(readerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skipped[0].reason").value("QUANTITY_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.cart.items[0].quantity").value(10));
    }
}
