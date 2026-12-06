package com.bookworm.bookstore.wishlist.web;

import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.wishlist.dto.FollowedWriterResponse;
import com.bookworm.bookstore.wishlist.service.WriterFollowService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/me/writers")
public class WriterFollowController {

    private final WriterFollowService writerFollowService;

    public WriterFollowController(WriterFollowService writerFollowService) {
        this.writerFollowService = writerFollowService;
    }

    @GetMapping
    public List<FollowedWriterResponse> list() {
        return writerFollowService.list();
    }

    @GetMapping("/books")
    public PageResponse<BookSummaryResponse> books(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        return writerFollowService.books(page, size);
    }

    @PutMapping("/{authorId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void follow(@PathVariable Long authorId) {
        writerFollowService.follow(authorId);
    }

    @DeleteMapping("/{authorId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollow(@PathVariable Long authorId) {
        writerFollowService.unfollow(authorId);
    }
}
