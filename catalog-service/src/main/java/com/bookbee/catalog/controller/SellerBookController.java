package com.bookbee.catalog.controller;

import com.bookbee.catalog.dto.BookRequest;
import com.bookbee.catalog.dto.BookResponse;
import com.bookbee.catalog.dto.PageResponse;
import com.bookbee.catalog.service.BookService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Book management for approved sellers. */
@RestController
@RequestMapping("/api/seller/books")
public class SellerBookController {

    private final BookService bookService;

    public SellerBookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    public PageResponse<BookResponse> myBooks(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return bookService.myBooks(sellerId(jwt), page, size);
    }

    @PostMapping
    public ResponseEntity<BookResponse> create(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody BookRequest request) {
        BookResponse created = bookService.create(request, sellerId(jwt));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public BookResponse update(@AuthenticationPrincipal Jwt jwt,
                               @PathVariable Long id,
                               @Valid @RequestBody BookRequest request) {
        return bookService.update(id, request, sellerId(jwt));
    }

    @DeleteMapping("/{id}")
    public BookResponse deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return bookService.deactivate(id, sellerId(jwt));
    }

    private Long sellerId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
