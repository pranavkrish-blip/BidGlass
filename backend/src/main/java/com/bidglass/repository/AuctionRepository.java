package com.bidglass.repository;

import com.bidglass.domain.Auction;
import com.bidglass.domain.enums.AuctionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AuctionRepository extends JpaRepository<Auction, Long>, JpaSpecificationExecutor<Auction> {

    Optional<Auction> findFirstByTitleIgnoreCase(String title);

    Page<Auction> findByStatus(AuctionStatus status, Pageable pageable);

    @Query("SELECT a FROM Auction a WHERE a.status = :status AND a.endTime <= :threshold")
    List<Auction> findEndingSoon(@Param("status") AuctionStatus status, @Param("threshold") Instant threshold);

    @Query("SELECT a FROM Auction a WHERE a.status = 'LIVE' AND a.endTime <= :now")
    List<Auction> findExpiredLiveAuctions(@Param("now") Instant now);

    @Query("SELECT a FROM Auction a WHERE a.status = 'SCHEDULED' AND a.startTime <= :now")
    List<Auction> findScheduledToStart(@Param("now") Instant now);

    long countByStatus(AuctionStatus status);
}
