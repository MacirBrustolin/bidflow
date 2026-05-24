package com.bidflow.bid.service;

import com.bidflow.bid.client.AuctionClient;
import com.bidflow.bid.domain.Bid;
import com.bidflow.bid.messaging.BidEventPublisher;
import com.bidflow.bid.repository.BidRepository;
import com.bidflow.bid.web.dto.PlaceBidRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class BidService {

    private final BidRepository bidRepository;
    private final AuctionClient auctionClient;
    private final BidEventPublisher eventPublisher;

    public BidService(
            BidRepository bidRepository,
            AuctionClient auctionClient,
            BidEventPublisher eventPublisher
    ) {
        this.bidRepository = bidRepository;
        this.auctionClient = auctionClient;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<Bid> listByAuction(UUID auctionId) {
        return bidRepository.findByAuctionIdOrderByPlacedAtDesc(auctionId);
    }

    @Transactional(readOnly = true)
    public Bid getRequired(UUID id) {
        return bidRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bid not found"));
    }

    @Transactional
    public Bid place(PlaceBidRequest request, Jwt jwt, String authorizationHeader) {
        var auction = auctionClient.getAuction(request.auctionId(), authorizationHeader);
        if (!auction.isLive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction is not live");
        }
        if (auction.sellerId().equals(jwt.getSubject())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller cannot bid on own auction");
        }
        if (request.amount().compareTo(auction.currentPrice()) <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Bid must be higher than current price " + auction.currentPrice()
            );
        }

        var bid = new Bid(request.auctionId(), jwt.getSubject(), request.amount());
        bid = bidRepository.save(bid);
        eventPublisher.publish(bid);
        return bid;
    }
}
