package com.bidflow.auction.service;

import com.bidflow.auction.client.BidClient;
import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionEventType;
import com.bidflow.auction.domain.enums.AuctionStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.repository.AcceptedBidRepository;
import com.bidflow.auction.repository.AuctionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuctionServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private AcceptedBidRepository acceptedBidRepository;

    @Mock
    private AuctionEventPublisher eventPublisher;

    @Mock
    private BidClient bidClient;

    @Mock
    private WatchlistService watchlistService;

    @Mock
    private OrderService orderService;

    private AuctionService auctionService;

    private UUID auctionId;
    private Auction liveAuction;

    @BeforeEach
    void setUp() {
        auctionService = new AuctionService(
                auctionRepository,
                acceptedBidRepository,
                eventPublisher,
                bidClient,
                watchlistService,
                orderService,
                30,
                30
        );
        auctionId = UUID.randomUUID();
        liveAuction = new Auction("Test", "Desc", "seller-1", new BigDecimal("10.00"), new BigDecimal("1.00"), null);
        liveAuction.markLive();
    }

    @Test
    void acceptBid_rejectsSellerSelfBid() {
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(liveAuction));

        assertThatThrownBy(() -> auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("20.00"), "seller-1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Seller cannot bid");

        assertThat(liveAuction.getCurrentPrice()).isEqualByComparingTo("10.00");
    }

    @Test
    void acceptBid_rejectsBelowMinimumIncrement() {
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(liveAuction));

        assertThatThrownBy(() -> auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("10.50"), "bidder-1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("at least");

        assertThat(liveAuction.getCurrentPrice()).isEqualByComparingTo("10.00");
    }

    @Test
    void acceptBid_publishesWhenPriceUpdated() {
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(liveAuction));

        auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("20.00"), "bidder-1");

        assertThat(liveAuction.getCurrentPrice()).isEqualByComparingTo("20.00");
        assertThat(liveAuction.getLeadingBidderId()).isEqualTo("bidder-1");
        verify(eventPublisher).publish(liveAuction, AuctionEventType.AUCTION_PRICE_UPDATED);
    }

    @Test
    void acceptBid_extendsEndsAtWhenBidInAntiSnipeWindow() {
        liveAuction.setEndsAt(java.time.Instant.now().plusSeconds(10));
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(liveAuction));

        auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("20.00"), "bidder-1");

        verify(auctionRepository).save(liveAuction);
        verify(eventPublisher).publish(liveAuction, AuctionEventType.AUCTION_EXTENDED);
    }

    @Test
    void applyBidPriceUpdate_ignoresWhenNotLive() {
        liveAuction.markEnded();
        when(auctionRepository.updatePriceIfHigher(auctionId, new BigDecimal("20.00"), "bidder-1", AuctionStatus.LIVE)).thenReturn(0);
        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(liveAuction));

        auctionService.applyBidPriceUpdate(auctionId, new BigDecimal("20.00"), "bidder-1");

        verify(eventPublisher, never()).publish(any(), any());
    }

    @Test
    void applyBidPriceUpdate_publishesWhenUpdated() {
        when(auctionRepository.updatePriceIfHigher(auctionId, new BigDecimal("20.00"), "bidder-1", AuctionStatus.LIVE)).thenReturn(1);
        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(liveAuction));

        auctionService.applyBidPriceUpdate(auctionId, new BigDecimal("20.00"), "bidder-1");

        verify(eventPublisher).publish(liveAuction, AuctionEventType.AUCTION_PRICE_UPDATED);
    }
}
