package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Resolves seed ids by natural key (never hard-code numeric ids). */
@Component
public class SeedLookup {

    private final JdbcTemplate jdbc;
    private final UserRepository userRepository;

    public SeedLookup(JdbcTemplate jdbc, UserRepository userRepository) {
        this.jdbc = jdbc;
        this.userRepository = userRepository;
    }

    public Long bookId(String slug) {
        return jdbc.queryForObject("select id from books where slug = ?", Long.class, slug);
    }

    public Long authorId(String slug) {
        return jdbc.queryForObject("select id from authors where slug = ?", Long.class, slug);
    }

    public Long publisherId(String slug) {
        return jdbc.queryForObject("select id from publishers where slug = ?", Long.class, slug);
    }

    public Long categoryId(String slug) {
        return jdbc.queryForObject("select id from categories where slug = ?", Long.class, slug);
    }

    public Long catalogId(String slug) {
        return jdbc.queryForObject("select id from catalogs where slug = ?", Long.class, slug);
    }

    public Long storeId(String code) {
        return jdbc.queryForObject("select id from stores where code = ?", Long.class, code);
    }

    public Long readerId() {
        return userRepository.findByEmailIgnoreCase(SeedData.READER_EMAIL).orElseThrow().getId();
    }
}
