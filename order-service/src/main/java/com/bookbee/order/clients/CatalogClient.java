package com.bookbee.order.clients;

import com.bookbee.order.dto.StockReleaseRequest;
import com.bookbee.order.dto.StockReserveRequest;
import com.bookbee.order.dto.StockReserveResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "catalog-service")
public interface CatalogClient {

    @PostMapping("/api/books/internal/reserve")
    StockReserveResponse reserve(@RequestBody StockReserveRequest request);

    @PostMapping("/api/books/internal/release")
    void release(@RequestBody StockReleaseRequest request);
}
