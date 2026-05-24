package com.bidflow.auction.service;

import com.bidflow.auction.client.BidClient;
import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.domain.AuctionStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.messaging.AuctionEventType;
import com.bidflow.auction.repository.AuctionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuctionServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private AuctionEventPublisher eventPublisher;

    @Mock
    private BidClient bidClient;

    @InjectMocks
    private AuctionService auctionService;

    private UUID auctionId;
    private Auction liveAuction;

    @BeforeEach
    void setUp() {
        auctionId = UUID.randomUUID();
        liveAuction = new Auction("Test", "Desc", "seller-1", new BigDecimal("10.00"));
        liveAuction.markLive();
    }

    @Test
    void acceptBid_rejectsSellerSelfBid() {
        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(liveAuction));

        assertThatThrownBy(() -> auctionService.acceptBid(auctionId, new BigDecimal("20.00"), "seller-1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Seller cannot bid");

        verify(auctionRepository, never()).updatePriceIfHigher(any(), any(), any());
    }

    @Test
    void acceptBid_publishesWhenPriceUpdated() {
        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(liveAuction));
        when(auctionRepository.updatePriceIfHigher(auctionId, new BigDecimal("20.00"), "bidder-1")).thenReturn(1);

        var result = auctionService.acceptBid(auctionId, new BigDecimal("20.00"), "bidder-1");

        assertThat(result).isNotNull();
        verify(eventPublisher).publish(liveAuction, AuctionEventType.AUCTION_PRICE_UPDATED);
    }

    @Test
    void applyBidPriceUpdate_ignoresWhenNotLive() {
        liveAuction.markEnded();
        when(auctionRepository.updatePriceIfHigher(auctionId, new BigDecimal("20.00"), "bidder-1")).thenReturn(0);
        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(liveAuction));

        auctionService.applyBidPriceUpdate(auctionId, new BigDecimal("20.00"), "bidder-1");

        verify(eventPublisher, never()).publish(any(), any());
    }

    @Test
    void applyBidPriceUpdate_publishesWhenUpdated() {
        when(auctionRepository.updatePriceIfHigher(auctionId, new BigDecimal("20.00"), "bidder-1")).thenReturn(1);
        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(liveAuction));

        auctionService.applyBidPriceUpdate(auctionId, new BigDecimal("20.00"), "bidder-1");

        verify(eventPublisher).publish(liveAuction, AuctionEventType.AUCTION_PRICE_UPDATED);
    }
}
