package com.bookworm.bookstore.admin.catalog.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.admin.catalog.dto.BookRequest;
import com.bookworm.bookstore.admin.catalog.dto.StockUpdateRequest;
import com.bookworm.bookstore.admin.catalog.service.AdminBookService;
import com.bookworm.bookstore.common.dto.BookDetailResponse;
import com.bookworm.bookstore.common.web.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/admin/books")
public class AdminBookController {

    private final AdminBookService service;

    public AdminBookController(AdminBookService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<BookDetailResponse> list(@RequestParam(required = false) String q,
                                                 @RequestParam(required = false) Boolean active,
                                                 @RequestParam(required = false) Long catalogId,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return service.list(q, active, catalogId, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<BookDetailResponse> create(@Valid @RequestBody BookRequest request) {
        BookDetailResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @GetMapping("/{bookId}")
    public BookDetailResponse get(@PathVariable Long bookId) {
        return service.get(bookId);
    }

    @PutMapping("/{bookId}")
    public BookDetailResponse update(@PathVariable Long bookId, @Valid @RequestBody BookRequest request) {
        return service.update(bookId, request);
    }

    @DeleteMapping("/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> delete(@PathVariable Long bookId) {
        service.delete(bookId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{bookId}/stock")
    public BookDetailResponse setStock(@PathVariable Long bookId, @Valid @RequestBody StockUpdateRequest request) {
        return service.setStock(bookId, request);
    }
}
