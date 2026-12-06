package com.bookworm.bookstore.admin.catalog.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.admin.catalog.dto.AuthorRequest;
import com.bookworm.bookstore.admin.catalog.service.AdminAuthorService;
import com.bookworm.bookstore.catalog.dto.AuthorDetailResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/admin/authors")
public class AdminAuthorController {

    private final AdminAuthorService service;

    public AdminAuthorController(AdminAuthorService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<AuthorDetailResponse> create(@Valid @RequestBody AuthorRequest request) {
        AuthorDetailResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @PutMapping("/{authorId}")
    public AuthorDetailResponse update(@PathVariable Long authorId, @Valid @RequestBody AuthorRequest request) {
        return service.update(authorId, request);
    }

    @DeleteMapping("/{authorId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> delete(@PathVariable Long authorId) {
        service.delete(authorId);
        return ResponseEntity.noContent().build();
    }
}
