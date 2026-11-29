package com.bidglass.repository;

import com.bidglass.domain.Auction;
import com.bidglass.domain.enums.AuctionStatus;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds portable, typed predicates for optional auction search filters. */
public final class AuctionSpecifications {

    private AuctionSpecifications() {}

    public static Specification<Auction> search(String query, String category, AuctionStatus status) {
        return search(query, category, status, false);
    }

    public static Specification<Auction> search(String query, String category, AuctionStatus status, boolean includeHidden) {
        String normalizedQuery = query == null || query.isBlank()
                ? null
                : query.trim().toLowerCase(Locale.ROOT);
        String normalizedCategory = category == null || category.isBlank()
                ? null
                : category.trim().toLowerCase(Locale.ROOT);

        return (root, criteriaQuery, criteriaBuilder) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (normalizedQuery != null) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.<String>get("title")),
                        "%" + normalizedQuery + "%"));
            }
            if (normalizedCategory != null) {
                predicates.add(criteriaBuilder.equal(
                        criteriaBuilder.lower(root.<String>get("category")),
                        normalizedCategory));
            }
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (!includeHidden) {
                predicates.add(criteriaBuilder.isFalse(root.get("hiddenFromPublic")));
            }
            return criteriaBuilder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
