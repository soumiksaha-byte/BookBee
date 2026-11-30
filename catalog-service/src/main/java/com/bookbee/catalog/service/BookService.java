package com.bookbee.catalog.service;

import com.bookbee.catalog.dto.BookRequest;
import com.bookbee.catalog.dto.BookResponse;
import com.bookbee.catalog.dto.BookSnapshot;
import com.bookbee.catalog.dto.PageResponse;
import com.bookbee.catalog.dto.StockReleaseRequest;
import com.bookbee.catalog.dto.StockReserveRequest;
import com.bookbee.catalog.dto.StockReserveResponse;
import com.bookbee.catalog.exception.ApiException;
import com.bookbee.catalog.model.Book;
import com.bookbee.catalog.repository.BookRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("price", "title", "createdAt", "stockQuantity");

    private final BookRepository bookRepository;

    public BookService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    // ---------- Public browse ----------

    public PageResponse<BookResponse> search(String search, String category, int page, int size, String sort) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size), parseSort(sort));
        Specification<Book> spec = buildSpec(search, category, true);
        Page<BookResponse> result = bookRepository.findAll(spec, pageable).map(BookResponse::from);
        return PageResponse.from(result);
    }

    public BookResponse getPublic(Long id) {
        Book book = find(id);
        if (!book.isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Book not found");
        }
        return BookResponse.from(book);
    }

    public List<String> categories() {
        return bookRepository.findDistinctCategories();
    }

    // ---------- Seller management ----------

    public PageResponse<BookResponse> myBooks(Long sellerId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Specification<Book> spec = (root, query, cb) -> cb.equal(root.get("sellerId"), sellerId);
        Page<BookResponse> result = bookRepository.findAll(spec, pageable).map(BookResponse::from);
        return PageResponse.from(result);
    }

    public BookResponse create(BookRequest request, Long sellerId) {
        Book book = new Book();
        book.setTitle(request.title().trim());
        book.setAuthor(request.author().trim());
        book.setIsbn(request.isbn().trim());
        book.setDescription(request.description());
        book.setPrice(request.price());
        book.setCurrency(request.currency() == null || request.currency().isBlank()
                ? "usd" : request.currency().trim().toLowerCase(Locale.ROOT));
        book.setStockQuantity(request.stockQuantity());
        book.setCategory(request.category());
        book.setImageUrl(request.imageUrl());
        book.setSellerId(sellerId);
        book.setActive(true);
        return BookResponse.from(bookRepository.save(book));
    }

    public BookResponse update(Long id, BookRequest request, Long sellerId) {
        Book book = findOwned(id, sellerId);
        book.setTitle(request.title().trim());
        book.setAuthor(request.author().trim());
        book.setIsbn(request.isbn().trim());
        book.setDescription(request.description());
        book.setPrice(request.price());
        if (request.currency() != null && !request.currency().isBlank()) {
            book.setCurrency(request.currency().trim().toLowerCase(Locale.ROOT));
        }
        book.setStockQuantity(request.stockQuantity());
        book.setCategory(request.category());
        book.setImageUrl(request.imageUrl());
        return BookResponse.from(bookRepository.save(book));
    }

    /** Soft delete: the book disappears from the public catalogue but history is kept. */
    public BookResponse deactivate(Long id, Long sellerId) {
        Book book = findOwned(id, sellerId);
        book.setActive(false);
        return BookResponse.from(bookRepository.save(book));
    }

    // ---------- Internal: called by order-service ----------

    @Transactional
    public StockReserveResponse reserve(StockReserveRequest request) {
        List<BookSnapshot> snapshots = new ArrayList<>();
        for (var item : request.items()) {
            Book book = bookRepository.findById(item.bookId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                            "Book not found: " + item.bookId()));
            if (!book.isActive()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Book is no longer available: " + book.getTitle());
            }
            int updated = bookRepository.decrementStock(book.getId(), item.quantity());
            if (updated == 0) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Insufficient stock for book '" + book.getTitle() + "'");
            }
            snapshots.add(new BookSnapshot(
                    book.getId(),
                    book.getTitle(),
                    book.getAuthor(),
                    book.getPrice(),
                    book.getCurrency(),
                    book.getStockQuantity() - item.quantity(),
                    book.getSellerId()));
        }
        return new StockReserveResponse(snapshots);
    }

    @Transactional
    public void release(StockReleaseRequest request) {
        if (request.items() == null) {
            return;
        }
        for (var item : request.items()) {
            bookRepository.incrementStock(item.bookId(), item.quantity());
        }
    }

    public BookSnapshot snapshot(Long id) {
        Book book = find(id);
        return new BookSnapshot(
                book.getId(),
                book.getTitle(),
                book.getAuthor(),
                book.getPrice(),
                book.getCurrency(),
                book.getStockQuantity(),
                book.getSellerId());
    }

    // ---------- Helpers ----------

    private Specification<Book> buildSpec(String search, String category, boolean onlyActive) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (onlyActive) {
                predicates.add(cb.isTrue(root.get("active")));
            }
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(root.get("author")), like),
                        cb.like(cb.lower(root.get("isbn")), like)));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")),
                        category.trim().toLowerCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        Sort.Direction direction = parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc")
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction, field);
    }

    private int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, 100);
    }

    private Book find(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Book not found"));
    }

    private Book findOwned(Long id, Long sellerId) {
        Book book = find(id);
        if (!book.getSellerId().equals(sellerId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Book not found");
        }
        return book;
    }
}
