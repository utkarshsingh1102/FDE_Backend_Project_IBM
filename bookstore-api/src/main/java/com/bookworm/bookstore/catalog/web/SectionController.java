package com.bookworm.bookstore.catalog.web;

import com.bookworm.bookstore.catalog.service.SectionService;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/sections")
@Validated
public class SectionController {

    private final SectionService sectionService;

    public SectionController(SectionService sectionService) {
        this.sectionService = sectionService;
    }

    @GetMapping("/recommended")
    public List<BookSummaryResponse> recommended(@RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return sectionService.recommended(limit);
    }

    @GetMapping("/bestsellers")
    public List<BookSummaryResponse> bestsellers(@RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return sectionService.bestsellers(limit);
    }

    @GetMapping("/new-launches")
    public List<BookSummaryResponse> newLaunches(@RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return sectionService.newLaunches(limit);
    }
}
