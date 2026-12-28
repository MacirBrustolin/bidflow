package com.bidflow.bid.application.port.out;

import com.bidflow.bid.domain.exception.AuctionUnavailableException;
import com.bidflow.bid.domain.model.Auction;
import com.bidflow.bid.domain.model.Bid;

import java.util.UUID;

/** O que o bid-service precisa do leilão. Se é por HTTP, e com qual token, é assunto do adaptador. */
public interface AuctionPort {

    Auction getAuction(UUID auctionId);

    Auction getPublicAuction(UUID auctionId);

    /**
     * Pede ao leilão que aceite o lance. Pode ser repetido: o leilão reconhece o id do lance e responde o mesmo.
     *
     * @throws AuctionUnavailableException se não houve resposta, e então não sabemos se o lance foi aceito
     */
    AuctionAnswer acceptBid(Bid bid);
}
