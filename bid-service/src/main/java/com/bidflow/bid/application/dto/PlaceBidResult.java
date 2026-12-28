package com.bidflow.bid.application.dto;

import com.bidflow.bid.domain.model.Bid;

/** {@code replayed}: o pedido já tinha sido atendido, e este é o lance daquela vez. */
public record PlaceBidResult(Bid bid, boolean replayed) {
}
