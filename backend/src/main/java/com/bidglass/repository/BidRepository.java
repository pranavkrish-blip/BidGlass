package com.bidglass.repository;

import com.bidglass.domain.Bid;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BidRepository extends JpaRepository<Bid, Long> {
    List<Bid> findByAuctionIdOrderByAmountDesc(Long auctionId);
    List<Bid> findByBidderId(Long bidderId);
    long countByAuctionId(Long auctionId);
    boolean existsByAuctionId(Long auctionId);
}
