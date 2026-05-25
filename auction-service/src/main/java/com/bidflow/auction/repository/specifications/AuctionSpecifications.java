package com.bidflow.auction.repository.specifications;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.entity.WatchlistEntry;
import com.bidflow.auction.domain.enums.AuctionStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class AuctionSpecifications {

    private AuctionSpecifications() {
    }

    public static Specification<Auction> filtered(
            AuctionStatus status,
            String sellerId,
            String search,
            boolean watchedOnly,
            String watcherUserId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (sellerId != null && !sellerId.isBlank()) {
                predicates.add(cb.equal(root.get("sellerId"), sellerId));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                var titleMatch = cb.like(cb.lower(root.get("title")), pattern);
                var descMatch = cb.like(cb.lower(root.get("description")), pattern);
                predicates.add(cb.or(titleMatch, descMatch));
            }
            if (watchedOnly && watcherUserId != null) {
                Subquery<UUID> subquery = query.subquery(UUID.class);
                var watchRoot = subquery.from(WatchlistEntry.class);
                subquery.select(watchRoot.get("auctionId"))
                        .where(cb.equal(watchRoot.get("userId"), watcherUserId));
                predicates.add(root.get("id").in(subquery));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
