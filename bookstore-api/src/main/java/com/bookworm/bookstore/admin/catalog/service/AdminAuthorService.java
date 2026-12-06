package com.bookworm.bookstore.admin.catalog.service;

import com.bookworm.bookstore.admin.catalog.dto.AuthorRequest;
import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.dto.AuthorDetailResponse;
import com.bookworm.bookstore.catalog.repository.AuthorRepository;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.wishlist.repository.AuthorFollowRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin CRUD for authors (FR-84). */
@Service
public class AdminAuthorService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthorService.class);

    private final AuthorRepository authorRepository;
    private final BookRepository bookRepository;
    private final AuthorFollowRepository followRepository;
    private final AdminMasterDataQuery query;
    private final SlugResolver slugResolver;

    public AdminAuthorService(AuthorRepository authorRepository, BookRepository bookRepository,
                              AuthorFollowRepository followRepository, AdminMasterDataQuery query,
                              SlugResolver slugResolver) {
        this.authorRepository = authorRepository;
        this.bookRepository = bookRepository;
        this.followRepository = followRepository;
        this.query = query;
        this.slugResolver = slugResolver;
    }

    @Transactional
    public AuthorDetailResponse create(AuthorRequest r) {
        Author author = new Author();
        author.setSlug(slugResolver.resolve("Author", r.slug(), r.name(), null, null));
        apply(author, r);
        author = authorRepository.saveAndFlush(author);
        log.info("author created id={} slug={}", author.getId(), author.getSlug());
        return response(author);
    }

    @Transactional
    public AuthorDetailResponse update(Long authorId, AuthorRequest r) {
        Author author = authorRepository.findById(authorId).orElseThrow(() -> NotFoundException.of("Author", authorId));
        author.setSlug(slugResolver.resolve("Author", r.slug(), r.name(), author.getSlug(), authorId));
        apply(author, r);
        author = authorRepository.saveAndFlush(author);
        log.info("author updated id={}", authorId);
        return response(author);
    }

    @Transactional
    public void delete(Long authorId) {
        Author author = authorRepository.findById(authorId).orElseThrow(() -> NotFoundException.of("Author", authorId));
        if (bookRepository.existsByAuthorId(authorId)) {
            throw new ConflictException(ErrorCode.RESOURCE_IN_USE, "Author " + authorId + " has books");
        }
        authorRepository.delete(author);
        log.info("author deleted id={}", authorId);
    }

    private static void apply(Author author, AuthorRequest r) {
        author.setName(r.name().trim());
        author.setBio(r.bio());
        author.setPhotoUrl(r.photoUrl());
    }

    private AuthorDetailResponse response(Author a) {
        return new AuthorDetailResponse(a.getId(), a.getName(), a.getSlug(), a.getPhotoUrl(),
                query.booksOfAuthor(a.getId()), a.getBio(), followRepository.countByAuthorId(a.getId()), false);
    }
}
