package com.bookworm.bookstore.admin.catalog.service;

import com.bookworm.bookstore.admin.catalog.dto.BookRequest;
import com.bookworm.bookstore.admin.catalog.dto.StockUpdateRequest;
import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.Category;
import com.bookworm.bookstore.catalog.domain.Publisher;
import com.bookworm.bookstore.catalog.repository.AuthorRepository;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.catalog.repository.CategoryRepository;
import com.bookworm.bookstore.catalog.repository.PublisherRepository;
import com.bookworm.bookstore.common.dto.BookDetailResponse;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.store.domain.Catalog;
import com.bookworm.bookstore.store.repository.CatalogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Admin book management (FR-83): list all, create, read, replace, soft-delete, set stock. */
@Service
public class AdminBookService {

    private static final Logger log = LoggerFactory.getLogger(AdminBookService.class);

    private final BookRepository bookRepository;
    private final CatalogRepository catalogRepository;
    private final AuthorRepository authorRepository;
    private final PublisherRepository publisherRepository;
    private final CategoryRepository categoryRepository;
    private final AdminMasterDataQuery query;
    private final SlugResolver slugResolver;
    private final BookMapper bookMapper;

    public AdminBookService(BookRepository bookRepository, CatalogRepository catalogRepository,
                            AuthorRepository authorRepository, PublisherRepository publisherRepository,
                            CategoryRepository categoryRepository, AdminMasterDataQuery query,
                            SlugResolver slugResolver, BookMapper bookMapper) {
        this.bookRepository = bookRepository;
        this.catalogRepository = catalogRepository;
        this.authorRepository = authorRepository;
        this.publisherRepository = publisherRepository;
        this.categoryRepository = categoryRepository;
        this.query = query;
        this.slugResolver = slugResolver;
        this.bookMapper = bookMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<BookDetailResponse> list(String q, Boolean active, Long catalogId, Integer page, Integer size) {
        Specification<Book> spec = (root, cq, cb) -> cb.conjunction();
        if (q != null && !q.isBlank()) {
            String pattern = "%" + q.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                    .replace("_", "\\_") + "%";
            spec = spec.and((root, cq, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, '\\'),
                    cb.like(cb.lower(root.get("isbn")), pattern, '\\'),
                    cb.like(cb.lower(root.join("author").get("name")), pattern, '\\')));
        }
        if (active != null) {
            spec = spec.and((root, cq, cb) -> cb.equal(root.get("active"), active));
        }
        if (catalogId != null) {
            spec = spec.and((root, cq, cb) -> cb.equal(root.get("catalog").get("id"), catalogId));
        }
        Page<Book> result = bookRepository.findAll(spec, PageRequests.of(page, size, Sort.by("id")));
        return PageResponse.from(result, bookMapper::toDetail);
    }

    @Transactional(readOnly = true)
    public BookDetailResponse get(Long bookId) {
        return bookMapper.toDetail(requireBook(bookId));
    }

    @Transactional
    public BookDetailResponse create(BookRequest r) {
        Book book = new Book();
        if (query.valueTaken("Book", "isbn", r.isbn(), null)) {
            throw new ConflictException(ErrorCode.ISBN_ALREADY_EXISTS, "ISBN " + r.isbn() + " already exists");
        }
        book.setSlug(slugResolver.resolve("Book", r.slug(), r.title(), null, null));
        apply(book, r);
        book = bookRepository.saveAndFlush(book);
        log.info("book created id={} isbn={}", book.getId(), book.getIsbn());
        return bookMapper.toDetail(book);
    }

    @Transactional
    public BookDetailResponse update(Long bookId, BookRequest r) {
        Book book = requireBook(bookId);
        if (query.valueTaken("Book", "isbn", r.isbn(), bookId)) {
            throw new ConflictException(ErrorCode.ISBN_ALREADY_EXISTS, "ISBN " + r.isbn() + " already exists");
        }
        book.setSlug(slugResolver.resolve("Book", r.slug(), r.title(), book.getSlug(), bookId));
        apply(book, r);
        book = bookRepository.saveAndFlush(book);
        log.info("book updated id={}", bookId);
        return bookMapper.toDetail(book);
    }

    @Transactional
    public void delete(Long bookId) {
        Book book = requireBook(bookId);
        book.setActive(false);
        bookRepository.saveAndFlush(book);
        log.info("book deactivated id={}", bookId);
    }

    @Transactional
    public BookDetailResponse setStock(Long bookId, StockUpdateRequest request) {
        Book book = requireBook(bookId);
        book.setStockQuantity(request.stockQuantity());
        book = bookRepository.saveAndFlush(book);
        log.info("book stock set id={} stock={}", bookId, request.stockQuantity());
        return bookMapper.toDetail(book);
    }

    private void apply(Book book, BookRequest r) {
        Catalog catalog = catalogRepository.findById(r.catalogId())
                .orElseThrow(() -> NotFoundException.of("Catalog", r.catalogId()));
        Author author = authorRepository.findById(r.authorId())
                .orElseThrow(() -> NotFoundException.of("Author", r.authorId()));
        Publisher publisher = publisherRepository.findById(r.publisherId())
                .orElseThrow(() -> NotFoundException.of("Publisher", r.publisherId()));
        Category primary = categoryRepository.findById(r.primaryCategoryId())
                .orElseThrow(() -> NotFoundException.of("Category", r.primaryCategoryId()));

        Set<Long> categoryIds = new HashSet<>();
        categoryIds.add(primary.getId());
        if (r.categoryIds() != null) {
            categoryIds.addAll(r.categoryIds());
        }
        List<Category> categories = categoryRepository.findAllById(categoryIds);
        if (categories.size() != categoryIds.size()) {
            Set<Long> found = new HashSet<>();
            categories.forEach(c -> found.add(c.getId()));
            categoryIds.removeAll(found);
            throw NotFoundException.of("Category", categoryIds.iterator().next());
        }

        book.setCatalog(catalog);
        book.setIsbn(r.isbn());
        book.setTitle(r.title().trim());
        book.setShortDescription(r.shortDescription());
        book.setDescription(r.description());
        book.setAuthor(author);
        book.setPublisher(publisher);
        book.setPrimaryCategory(primary);
        book.setCategories(new HashSet<>(categories));
        book.setFormat(r.format());
        book.setLanguage(r.language().trim());
        book.setPageCount(r.pageCount());
        book.setPrice(MoneyUtil.scale(r.price()));
        book.setStockQuantity(r.stockQuantity());
        book.setPublishedDate(r.publishedDate());
        book.setCoverFrontUrl(r.coverFrontUrl());
        book.setCoverBackUrl(r.coverBackUrl());
        book.setDeliveryDays(r.deliveryDays());
        book.setActive(r.active() == null || r.active());
    }

    private Book requireBook(Long bookId) {
        return bookRepository.findById(bookId).orElseThrow(() -> NotFoundException.of("Book", bookId));
    }
}
