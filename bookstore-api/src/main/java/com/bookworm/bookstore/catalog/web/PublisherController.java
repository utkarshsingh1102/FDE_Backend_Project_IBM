package com.bookworm.bookstore.catalog.web;

import com.bookworm.bookstore.catalog.dto.PublisherResponse;
import com.bookworm.bookstore.catalog.service.PublisherService;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.web.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/publishers")
public class PublisherController {

    private final PublisherService publisherService;

    public PublisherController(PublisherService publisherService) {
        this.publisherService = publisherService;
    }

    @GetMapping
    public PageResponse<PublisherResponse> list(@RequestParam(required = false) String q,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        return publisherService.list(q, page, size);
    }

    @GetMapping("/{publisherId}")
    public PublisherResponse get(@PathVariable Long publisherId) {
        return publisherService.get(publisherId);
    }

    @GetMapping("/{publisherId}/books")
    public PageResponse<BookSummaryResponse> books(@PathVariable Long publisherId,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        return publisherService.books(publisherId, page, size);
    }
}
