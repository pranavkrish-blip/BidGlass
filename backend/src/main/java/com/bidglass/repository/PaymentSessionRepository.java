package com.bidglass.repository;

import com.bidglass.domain.PaymentSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentSessionRepository extends JpaRepository<PaymentSession, Long> {
    Optional<PaymentSession> findByAuctionId(Long auctionId);
}
