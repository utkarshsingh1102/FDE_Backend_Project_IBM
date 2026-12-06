package com.bookworm.bookstore.catalog.web;

import com.bookworm.bookstore.catalog.dto.AuthorDetailResponse;
import com.bookworm.bookstore.catalog.dto.AuthorSummaryResponse;
import com.bookworm.bookstore.catalog.service.AuthorService;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.web.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/authors")
public class AuthorController {

    private final AuthorService authorService;

    public AuthorController(AuthorService authorService) {
        this.authorService = authorService;
    }

    @GetMapping
    public PageResponse<AuthorSummaryResponse> list(@RequestParam(required = false) String q,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer size) {
        return authorService.list(q, page, size);
    }

    @GetMapping("/{authorId}")
    public AuthorDetailResponse get(@PathVariable Long authorId) {
        return authorService.get(authorId);
    }

    @GetMapping("/{authorId}/books")
    public PageResponse<BookSummaryResponse> books(@PathVariable Long authorId,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        return authorService.books(authorId, page, size);
    }
}
