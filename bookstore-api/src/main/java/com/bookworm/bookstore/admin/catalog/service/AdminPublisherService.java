package com.bookworm.bookstore.admin.catalog.service;

import com.bookworm.bookstore.admin.catalog.dto.PublisherRequest;
import com.bookworm.bookstore.catalog.domain.Publisher;
import com.bookworm.bookstore.catalog.dto.PublisherResponse;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.catalog.repository.PublisherRepository;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin CRUD for publishers (FR-84). */
@Service
public class AdminPublisherService {

    private static final Logger log = LoggerFactory.getLogger(AdminPublisherService.class);

    private final PublisherRepository publisherRepository;
    private final BookRepository bookRepository;
    private final AdminMasterDataQuery query;
    private final SlugResolver slugResolver;

    public AdminPublisherService(PublisherRepository publisherRepository, BookRepository bookRepository,
                                 AdminMasterDataQuery query, SlugResolver slugResolver) {
        this.publisherRepository = publisherRepository;
        this.bookRepository = bookRepository;
        this.query = query;
        this.slugResolver = slugResolver;
    }

    @Transactional
    public PublisherResponse create(PublisherRequest r) {
        Publisher publisher = new Publisher();
        publisher.setSlug(slugResolver.resolve("Publisher", r.slug(), r.name(), null, null));
        apply(publisher, r);
        publisher = publisherRepository.saveAndFlush(publisher);
        log.info("publisher created id={} slug={}", publisher.getId(), publisher.getSlug());
        return response(publisher);
    }

    @Transactional
    public PublisherResponse update(Long publisherId, PublisherRequest r) {
        Publisher publisher = publisherRepository.findById(publisherId)
                .orElseThrow(() -> NotFoundException.of("Publisher", publisherId));
        publisher.setSlug(slugResolver.resolve("Publisher", r.slug(), r.name(), publisher.getSlug(), publisherId));
        apply(publisher, r);
        publisher = publisherRepository.saveAndFlush(publisher);
        log.info("publisher updated id={}", publisherId);
        return response(publisher);
    }

    @Transactional
    public void delete(Long publisherId) {
        Publisher publisher = publisherRepository.findById(publisherId)
                .orElseThrow(() -> NotFoundException.of("Publisher", publisherId));
        if (bookRepository.existsByPublisherId(publisherId)) {
            throw new ConflictException(ErrorCode.RESOURCE_IN_USE, "Publisher " + publisherId + " has books");
        }
        publisherRepository.delete(publisher);
        log.info("publisher deleted id={}", publisherId);
    }

    private static void apply(Publisher publisher, PublisherRequest r) {
        publisher.setName(r.name().trim());
        publisher.setDescription(r.description());
        publisher.setWebsite(r.website());
        publisher.setLogoUrl(r.logoUrl());
    }

    private PublisherResponse response(Publisher p) {
        return new PublisherResponse(p.getId(), p.getName(), p.getSlug(), p.getDescription(), p.getWebsite(),
                p.getLogoUrl(), query.booksOfPublisher(p.getId()));
    }
}
