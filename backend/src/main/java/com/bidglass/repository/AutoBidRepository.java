package com.bidglass.repository;

import com.bidglass.domain.AutoBid;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AutoBidRepository extends JpaRepository<AutoBid, Long> {
    Optional<AutoBid> findByAuctionIdAndUserId(Long auctionId, Long userId);
    List<AutoBid> findByAuctionIdOrderByCreatedAtAscIdAsc(Long auctionId);
    void deleteByAuctionIdAndUserId(Long auctionId, Long userId);
}
