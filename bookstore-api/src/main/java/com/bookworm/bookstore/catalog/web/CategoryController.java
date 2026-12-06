package com.bookworm.bookstore.catalog.web;

import com.bookworm.bookstore.catalog.dto.CategoryResponse;
import com.bookworm.bookstore.catalog.service.CategoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public List<CategoryResponse> list() {
        return categoryService.list();
    }

    @GetMapping("/{slug}")
    public CategoryResponse get(@PathVariable String slug) {
        return categoryService.getBySlug(slug);
    }
}
