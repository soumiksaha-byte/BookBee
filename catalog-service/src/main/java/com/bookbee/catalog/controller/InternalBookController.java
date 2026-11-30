package com.bookbee.catalog.controller;

import com.bookbee.catalog.dto.BookSnapshot;
import com.bookbee.catalog.dto.StockReleaseRequest;
import com.bookbee.catalog.dto.StockReserveRequest;
import com.bookbee.catalog.dto.StockReserveResponse;
import com.bookbee.catalog.service.BookService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal endpoints consumed by order-service via service-to-service calls.
 * Guarded by the X-Internal-Key header (see InternalKeyFilter).
 */
@RestController
@RequestMapping("/api/books/internal")
public class InternalBookController {

    private final BookService bookService;

    public InternalBookController(BookService bookService) {
        this.bookService = bookService;
    }

    @PostMapping("/reserve")
    public StockReserveResponse reserve(@Valid @RequestBody StockReserveRequest request) {
        return bookService.reserve(request);
    }

    @PostMapping("/release")
    public void release(@RequestBody StockReleaseRequest request) {
        bookService.release(request);
    }

    @GetMapping("/{id}")
    public BookSnapshot snapshot(@PathVariable Long id) {
        return bookService.snapshot(id);
    }
}
