package com.bookworm.bookstore.common.mapper;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookDetailResponse;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.dto.CategoryRef;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Transactional
class BookMapperTest {

    @Autowired BookRepository bookRepository;
    @Autowired BookMapper bookMapper;
    @Autowired BookAccessGuard guard;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private Book bySlug(String slug) {
        return bookRepository.findAll().stream().filter(b -> slug.equals(b.getSlug())).findFirst().orElseThrow();
    }

    @Test
    void detailOfJoyOfMinimalism() {
        BookDetailResponse d = bookMapper.toDetail(bySlug(SeedData.JOY_OF_MINIMALISM_SLUG));
        assertThat(d.title()).isEqualTo("Joy of Minimalism");
        assertThat(d.breadcrumb()).extracting(CategoryRef::name).containsExactly("Non-Fiction", "Self-help");
        assertThat(d.copiesSold()).isEqualTo(145);
        assertThat(d.publisher().name()).isEqualTo("ABC Publishers");
        assertThat(d.estimatedDeliveryDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(d.membersOnly()).isFalse();
        assertThat(d.isbn()).isEqualTo(SeedData.JOY_OF_MINIMALISM_ISBN);

        BookSummaryResponse s = bookMapper.toSummary(bySlug(SeedData.JOY_OF_MINIMALISM_SLUG));
        assertThat(s.tags()).isNotEmpty();
        assertThat(s.inStock()).isTrue();
        assertThat(s.author().name()).isEqualTo("Daniel Reed");
    }

    @Test
    void membersOnlyBooksAreHiddenFromGuests() {
        Book members = bySlug(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        assertThat(members.getCatalog().getVisibility()).isEqualTo(CatalogVisibility.MEMBERS_ONLY);

        assertThat(guard.visibleCatalogTypes()).containsExactly(CatalogVisibility.PUBLIC);
        assertThat(guard.isVisible(members)).isFalse();
        assertThatThrownBy(() -> guard.requireVisibleBook(members.getId())).isInstanceOf(NotFoundException.class)
                .hasMessage("Book " + members.getId() + " not found");
        assertThat(guard.requireVisibleBook(bySlug(SeedData.JOY_OF_MINIMALISM_SLUG).getId())).isNotNull();

        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("42").claim("roles", List.of("CUSTOMER"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")), "42"));
        assertThat(guard.isVisible(members)).isTrue();
        assertThat(guard.requireVisibleBook(members.getId()).getId()).isEqualTo(members.getId());
    }
}
