package com.bookworm.bookstore.admin.catalog.service;

import com.bookworm.bookstore.admin.catalog.dto.CategoryRequest;
import com.bookworm.bookstore.catalog.domain.Category;
import com.bookworm.bookstore.catalog.dto.CategoryResponse;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.catalog.repository.CategoryRepository;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin CRUD for categories (FR-84). */
@Service
public class AdminCategoryService {

    private static final Logger log = LoggerFactory.getLogger(AdminCategoryService.class);

    private final CategoryRepository categoryRepository;
    private final BookRepository bookRepository;
    private final AdminMasterDataQuery query;
    private final SlugResolver slugResolver;

    public AdminCategoryService(CategoryRepository categoryRepository, BookRepository bookRepository,
                                AdminMasterDataQuery query, SlugResolver slugResolver) {
        this.categoryRepository = categoryRepository;
        this.bookRepository = bookRepository;
        this.query = query;
        this.slugResolver = slugResolver;
    }

    @Transactional
    public CategoryResponse create(CategoryRequest r) {
        Category category = new Category();
        category.setSlug(slugResolver.resolve("Category", r.slug(), r.name(), null, null));
        apply(category, r);
        category = categoryRepository.saveAndFlush(category);
        log.info("category created id={} slug={}", category.getId(), category.getSlug());
        return response(category);
    }

    @Transactional
    public CategoryResponse update(Long categoryId, CategoryRequest r) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> NotFoundException.of("Category", categoryId));
        category.setSlug(slugResolver.resolve("Category", r.slug(), r.name(), category.getSlug(), categoryId));
        apply(category, r);
        category = categoryRepository.saveAndFlush(category);
        log.info("category updated id={}", categoryId);
        return response(category);
    }

    @Transactional
    public void delete(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> NotFoundException.of("Category", categoryId));
        if (categoryRepository.existsByParentId(categoryId)) {
            throw new ConflictException(ErrorCode.RESOURCE_IN_USE, "Category " + categoryId + " has child categories");
        }
        if (bookRepository.existsByPrimaryCategoryId(categoryId) || bookRepository.isCategoryUsed(categoryId)) {
            throw new ConflictException(ErrorCode.RESOURCE_IN_USE, "Category " + categoryId + " is used by books");
        }
        categoryRepository.delete(category);
        log.info("category deleted id={}", categoryId);
    }

    private void apply(Category category, CategoryRequest r) {
        Category parent = null;
        if (r.parentId() != null) {
            if (r.parentId().equals(category.getId())) {
                throw RequestValidationException.of("parentId", "a category cannot be its own parent");
            }
            parent = categoryRepository.findById(r.parentId())
                    .orElseThrow(() -> NotFoundException.of("Category", r.parentId()));
            for (Category up = parent; up != null; up = up.getParent()) {
                if (category.getId() != null && category.getId().equals(up.getId())) {
                    throw RequestValidationException.of("parentId", "a category cannot be moved under its own descendant");
                }
            }
        }
        category.setName(r.name().trim());
        category.setDescription(r.description());
        category.setParent(parent);
        category.setShowInMenu(r.showInMenu() == null || r.showInMenu());
        category.setSortOrder(r.sortOrder() == null ? 0 : r.sortOrder());
    }

    private CategoryResponse response(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getSlug(), c.getDescription(),
                c.getParent() == null ? null : c.getParent().getId(), c.isShowInMenu(), c.getSortOrder(),
                query.booksOfCategory(c.getId()));
    }
}
