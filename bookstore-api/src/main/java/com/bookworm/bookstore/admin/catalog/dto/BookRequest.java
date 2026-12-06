package com.bookworm.bookstore.admin.catalog.dto;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code BookRequest}. */
public record BookRequest(
        @NotNull Long catalogId,
        @NotBlank @Pattern(regexp = "^[0-9X-]{10,17}$", message = "must be 10-17 characters of 0-9, X or '-'")
        String isbn,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 220) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "must be a lowercase kebab-case slug")
        String slug,
        @NotBlank @Size(max = 255) String shortDescription,
        @Size(max = 4000) String description,
        @NotNull Long authorId,
        @NotNull Long publisherId,
        @NotNull Long primaryCategoryId,
        List<Long> categoryIds,
        @NotNull BookFormat format,
        @NotBlank @Size(max = 30) String language,
        @Min(1) Integer pageCount,
        @NotNull @DecimalMin("0.01") BigDecimal price,
        @NotNull @Min(0) Integer stockQuantity,
        LocalDate publishedDate,
        @Size(max = 500) String coverFrontUrl,
        @Size(max = 500) String coverBackUrl,
        @NotNull @Min(0) @Max(15) Integer deliveryDays,
        Boolean active) {
}
