package com.bidflow.bid.application.port.out;

import com.bidflow.bid.domain.model.Auction;

import java.math.BigDecimal;
import java.util.UUID;

/** O que o bid-service precisa do leilão. Se é por HTTP, e com qual token, é assunto do adaptador. */
public interface AuctionPort {

    Auction getAuction(UUID auctionId);

    Auction getPublicAuction(UUID auctionId);

    /** Pede ao leilão que aceite o lance. A decisão é dele, e uma recusa chega como exceção. */
    void acceptBid(UUID auctionId, BigDecimal amount, String bidderId);
}
