package com.bidflow.bid.application.port.out;

/** O que o leilão respondeu sobre um lance. Ficar sem resposta não é uma recusa, e por isso não está aqui. */
public sealed interface AuctionAnswer {

    record Accepted(String auctionTitle, String previousLeaderId) implements AuctionAnswer {
    }

    record Refused(String reason) implements AuctionAnswer {
    }
}
