package com.bidflow.bid.service;

import com.bidflow.bid.client.AuctionClient;
import com.bidflow.bid.domain.Bid;
import com.bidflow.bid.domain.BidIdempotency;
import com.bidflow.bid.messaging.BidEventPublisher;
import com.bidflow.bid.repository.BidIdempotencyRepository;
import com.bidflow.bid.repository.BidRepository;
import com.bidflow.bid.web.dto.PlaceBidRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BidServiceTest {

    @Mock
    private BidRepository bidRepository;

    @Mock
    private BidIdempotencyRepository idempotencyRepository;

    @Mock
    private AuctionClient auctionClient;

    @Mock
    private BidEventPublisher eventPublisher;

    @InjectMocks
    private BidService bidService;

    @Test
    void place_acceptsOnAuctionBeforeSavingBid() {
        var auctionId = UUID.randomUUID();
        var jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("bidder-1")
                .build();
        var request = new PlaceBidRequest(auctionId, new BigDecimal("25.00"));

        when(auctionClient.acceptBid(auctionId, request.amount(), "Bearer token"))
                .thenReturn(new AuctionClient.AuctionSnapshot(
                        auctionId, "seller-1", "LIVE", new BigDecimal("25.00"), "bidder-1", null
                ));
        when(bidRepository.save(any(Bid.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = bidService.place(request, jwt, "Bearer token", null);

        assertThat(result.replayed()).isFalse();
        assertThat(result.bid().getBidderId()).isEqualTo("bidder-1");
        verify(auctionClient).acceptBid(auctionId, request.amount(), "Bearer token");
        verify(eventPublisher).publish(any(Bid.class));
    }

    @Test
    void place_replaysStoredBidForIdempotencyKey() {
        var auctionId = UUID.randomUUID();
        var bidId = UUID.randomUUID();
        var jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("bidder-1")
                .build();
        var request = new PlaceBidRequest(auctionId, new BigDecimal("25.00"));
        var existingBid = new Bid(auctionId, "bidder-1", new BigDecimal("25.00"));

        when(idempotencyRepository.findByBidderIdAndIdempotencyKey("bidder-1", "key-1"))
                .thenReturn(Optional.of(new BidIdempotency("bidder-1", "key-1", bidId)));
        when(bidRepository.findById(bidId)).thenReturn(Optional.of(existingBid));

        var result = bidService.place(request, jwt, "Bearer token", "key-1");

        assertThat(result.replayed()).isTrue();
        assertThat(result.bid()).isEqualTo(existingBid);
        verify(auctionClient, never()).acceptBid(any(), any(), any());
        verify(eventPublisher, never()).publish(any());
    }
}
