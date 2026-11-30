package com.bookbee.payment.repository;

import com.bookbee.payment.model.Payment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findFirstByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<Payment> findFirstByProviderRef(String providerRef);

    List<Payment> findByBuyerIdOrderByCreatedAtDesc(Long buyerId);
}
