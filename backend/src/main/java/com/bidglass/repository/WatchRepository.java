package com.bidglass.repository;

import com.bidglass.domain.Watch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WatchRepository extends JpaRepository<Watch, Long> {
    Optional<Watch> findByUserIdAndAuctionId(Long userId, Long auctionId);
    List<Watch> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<Watch> findByAuctionId(Long auctionId);
    void deleteByUserIdAndAuctionId(Long userId, Long auctionId);
}
