package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Category;
import com.bookworm.bookstore.catalog.dto.CategoryResponse;
import com.bookworm.bookstore.catalog.repository.CategoryRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Category browsing (FR-10). {@code bookCount} = books visible to the caller tagged with the category. */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final BookSearchQuery bookSearchQuery;
    private final BookAccessGuard accessGuard;

    public CategoryService(CategoryRepository categoryRepository, BookSearchQuery bookSearchQuery,
                           BookAccessGuard accessGuard) {
        this.categoryRepository = categoryRepository;
        this.bookSearchQuery = bookSearchQuery;
        this.accessGuard = accessGuard;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        Map<Long, Long> counts = bookSearchQuery.countVisibleByCategory(accessGuard.visibleCatalogTypes());
        return categoryRepository.findAllByOrderBySortOrderAscNameAsc().stream()
                .map(c -> toResponse(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse getBySlug(String slug) {
        Category category = categoryRepository.findBySlug(slug)
                .orElseThrow(() -> new NotFoundException("Category '" + slug + "' not found"));
        Map<Long, Long> counts = bookSearchQuery.countVisibleByCategory(accessGuard.visibleCatalogTypes());
        return toResponse(category, counts.getOrDefault(category.getId(), 0L));
    }

    /** The category id plus the ids of all its descendants; empty when the slug is unknown. */
    @Transactional(readOnly = true)
    public Set<Long> idsWithDescendants(String slug) {
        Set<Long> ids = new LinkedHashSet<>();
        categoryRepository.findBySlug(slug).ifPresent(root -> {
            List<Long> frontier = new ArrayList<>(List.of(root.getId()));
            while (!frontier.isEmpty()) {
                List<Long> next = new ArrayList<>();
                for (Long id : frontier) {
                    if (ids.add(id)) {
                        categoryRepository.findByParentId(id).forEach(child -> next.add(child.getId()));
                    }
                }
                frontier = next;
            }
        });
        return ids;
    }

    public static CategoryResponse toResponse(Category c, long bookCount) {
        return new CategoryResponse(c.getId(), c.getName(), c.getSlug(), c.getDescription(),
                c.getParent() == null ? null : c.getParent().getId(), c.isShowInMenu(), c.getSortOrder(), bookCount);
    }
}
