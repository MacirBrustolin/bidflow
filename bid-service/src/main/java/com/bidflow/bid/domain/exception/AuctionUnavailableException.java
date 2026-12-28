package com.bidflow.bid.domain.exception;

/** Ficamos sem resposta do leilão. Se era um pedido de aceite, ele pode ter sido atendido ou não. */
public class AuctionUnavailableException extends RuntimeException {

    public AuctionUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
