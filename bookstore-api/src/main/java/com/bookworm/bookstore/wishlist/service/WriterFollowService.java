package com.bookworm.bookstore.wishlist.service;

import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.repository.AuthorRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.UserRepository;
import com.bookworm.bookstore.wishlist.domain.AuthorFollow;
import com.bookworm.bookstore.wishlist.dto.FollowedWriterResponse;
import com.bookworm.bookstore.wishlist.repository.AuthorFollowRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class WriterFollowService {

    private static final Logger log = LoggerFactory.getLogger(WriterFollowService.class);

    private final AuthorFollowRepository followRepository;
    private final AuthorRepository authorRepository;
    private final UserRepository userRepository;
    private final WriterBookQuery writerBookQuery;
    private final BookAccessGuard bookAccessGuard;
    private final BookMapper bookMapper;
    private final CurrentUser currentUser;

    public WriterFollowService(AuthorFollowRepository followRepository, AuthorRepository authorRepository,
                               UserRepository userRepository, WriterBookQuery writerBookQuery,
                               BookAccessGuard bookAccessGuard, BookMapper bookMapper, CurrentUser currentUser) {
        this.followRepository = followRepository;
        this.authorRepository = authorRepository;
        this.userRepository = userRepository;
        this.writerBookQuery = writerBookQuery;
        this.bookAccessGuard = bookAccessGuard;
        this.bookMapper = bookMapper;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<FollowedWriterResponse> list() {
        List<AuthorFollow> follows = followRepository.findByUserIdOrderByCreatedAtDesc(currentUser.requireUserId());
        List<Long> ids = follows.stream().map(f -> f.getAuthor().getId()).toList();
        Map<Long, Long> counts = writerBookQuery.countVisibleByAuthor(ids, bookAccessGuard.visibleCatalogTypes());
        return follows.stream()
                .map(f -> FollowedWriterResponse.from(f.getAuthor(), counts.getOrDefault(f.getAuthor().getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummaryResponse> books(Integer page, Integer size) {
        List<Long> ids = followRepository.findByUserIdOrderByCreatedAtDesc(currentUser.requireUserId()).stream()
                .map(f -> f.getAuthor().getId()).toList();
        return PageResponse.from(writerBookQuery.findVisibleByAuthors(ids, bookAccessGuard.visibleCatalogTypes(),
                PageRequests.of(page, size)), bookMapper::toSummary);
    }

    @Transactional
    public void follow(Long authorId) {
        Long userId = currentUser.requireUserId();
        Author author = authorRepository.findById(authorId).orElseThrow(() -> NotFoundException.of("Author", authorId));
        if (followRepository.existsByUserIdAndAuthorId(userId, authorId)) {
            return;
        }
        User user = userRepository.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
        AuthorFollow follow = new AuthorFollow();
        follow.setUser(user);
        follow.setAuthor(author);
        followRepository.saveAndFlush(follow);
        log.info("author followed userId={} authorId={}", userId, authorId);
    }

    @Transactional
    public void unfollow(Long authorId) {
        followRepository.deleteByUserIdAndAuthorId(currentUser.requireUserId(), authorId);
    }
}
