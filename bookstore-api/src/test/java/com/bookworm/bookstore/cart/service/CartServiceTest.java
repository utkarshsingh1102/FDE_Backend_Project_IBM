package com.bookworm.bookstore.cart.service;

import com.bookworm.bookstore.cart.domain.Cart;
import com.bookworm.bookstore.cart.domain.CartItem;
import com.bookworm.bookstore.cart.dto.CartResponse;
import com.bookworm.bookstore.cart.repository.CartRepository;
import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.TestPolicies;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** UT-CRT-01: BR-CRT-1 quantity rules. */
class CartServiceTest {

    private static final Long USER = 42L;

    CartRepository cartRepository = mock(CartRepository.class);
    UserRepository userRepository = mock(UserRepository.class);
    BookAccessGuard guard = mock(BookAccessGuard.class);
    PolicyProvider policyProvider = mock(PolicyProvider.class);
    MutableClock clock = new MutableClock();
    CartService service = new CartService(cartRepository, userRepository, mock(OrderRepository.class), guard,
            policyProvider, new PricingCalculator(), new DeliveryEstimator(clock), clock);

    Cart cart;

    @BeforeEach
    void setUp() {
        when(policyProvider.current()).thenReturn(TestPolicies.defaultPolicy());
        when(guard.isVisible(any())).thenReturn(true);
        when(cartRepository.save(any(Cart.class))).thenAnswer(i -> i.getArgument(0));
        cart = new Cart();
        when(cartRepository.findByUserId(USER)).thenReturn(Optional.of(cart));
    }

    private static Book book(long id, BookFormat format, int stock) {
        Author author = new Author();
        author.setName("Daniel Reed");
        Book b = new Book();
        ReflectionTestUtils.setField(b, "id", id);
        b.setTitle("Book " + id);
        b.setAuthor(author);
        b.setFormat(format);
        b.setPrice(new BigDecimal("149.00"));
        b.setStockQuantity(stock);
        b.setDeliveryDays(2);
        return b;
    }

    private void inCart(Book b, int quantity) {
        CartItem item = new CartItem();
        item.setCart(cart);
        item.setBook(b);
        item.setQuantity(quantity);
        cart.getItems().add(item);
    }

    @Test
    void addIncrementsExistingQuantity() {
        Book b = book(1, BookFormat.PAPERBACK, 200);
        when(guard.requireVisibleBook(1L)).thenReturn(b);
        inCart(b, 2);
        CartResponse response = service.addItem(USER, 1L, 3);
        assertThat(cart.getItems()).hasSize(1);
        assertThat(cart.getItems().get(0).getQuantity()).isEqualTo(5);
        assertThat(response.totalQuantity()).isEqualTo(5);
        assertThat(response.summary().subtotal()).isEqualByComparingTo("745.00");
    }

    @Test
    void eleventhUnitExceedsLimit() {
        Book b = book(1, BookFormat.PAPERBACK, 200);
        when(guard.requireVisibleBook(1L)).thenReturn(b);
        inCart(b, 10);
        assertThatThrownBy(() -> service.addItem(USER, 1L, 1))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.QUANTITY_LIMIT_EXCEEDED));
        assertThat(cart.getItems().get(0).getQuantity()).isEqualTo(10);
    }

    @Test
    void ebookMaxOne() {
        Book b = book(2, BookFormat.EBOOK, 9999);
        when(guard.requireVisibleBook(2L)).thenReturn(b);
        assertThatThrownBy(() -> service.addItem(USER, 2L, 2))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.QUANTITY_LIMIT_EXCEEDED));
    }

    @Test
    void moreThanStockIsOutOfStock() {
        Book b = book(3, BookFormat.HARDCOVER, 3);
        when(guard.requireVisibleBook(3L)).thenReturn(b);
        assertThatThrownBy(() -> service.addItem(USER, 3L, 4))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.OUT_OF_STOCK));
        inCart(b, 1);
        when(guard.requireVisibleBook(3L)).thenReturn(b);
        assertThatThrownBy(() -> service.updateItem(USER, 3L, 4))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.OUT_OF_STOCK));
    }

    @Test
    void cartIsCreatedLazilyOnFirstAdd() {
        when(cartRepository.findByUserId(USER)).thenReturn(Optional.empty());
        when(userRepository.getReferenceById(USER)).thenReturn(new User());
        Book b = book(1, BookFormat.PAPERBACK, 200);
        when(guard.requireVisibleBook(1L)).thenReturn(b);
        CartResponse response = service.addItem(USER, 1L, 1);
        assertThat(response.items()).hasSize(1);
        assertThat(response.summary().deliveryCharge()).isEqualByComparingTo("50.00");   // REGIONAL assumption
    }
}
