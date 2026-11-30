package com.bookbee.catalog.repository;

import com.bookbee.catalog.model.Book;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {

    List<Book> findBySellerIdOrderByCreatedAtDesc(Long sellerId);

    @Query("SELECT DISTINCT b.category FROM Book b WHERE b.active = true AND b.category IS NOT NULL ORDER BY b.category")
    List<String> findDistinctCategories();

    /** Atomic stock decrement - returns 0 when there is not enough stock. */
    @Modifying
    @Query("UPDATE Book b SET b.stockQuantity = b.stockQuantity - :qty "
            + "WHERE b.id = :id AND b.stockQuantity >= :qty AND b.active = true")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying
    @Query("UPDATE Book b SET b.stockQuantity = b.stockQuantity + :qty WHERE b.id = :id")
    int incrementStock(@Param("id") Long id, @Param("qty") int qty);
}
