package com.bidflow.bid.infrastructure.web;

import com.bidflow.bid.domain.exception.AuctionNotFoundException;
import com.bidflow.bid.domain.exception.AuctionUnavailableException;
import com.bidflow.bid.domain.exception.BidHistoryNotPublicException;
import com.bidflow.bid.domain.exception.BidNotFoundException;
import com.bidflow.bid.domain.exception.BidRateLimitExceededException;
import com.bidflow.bid.domain.exception.BidRejectedException;
import com.bidflow.bid.domain.exception.InvalidMaxBidException;
import com.bidflow.bid.domain.exception.SellerCannotBidException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduz as recusas do núcleo para HTTP. O núcleo diz o que houve, e só aqui isso vira um código de status. */
@RestControllerAdvice
public class BidExceptionHandler {

    @ExceptionHandler(BidNotFoundException.class)
    ProblemDetail handleNotFound(BidNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(BidRejectedException.class)
    ProblemDetail handleRejected(BidRejectedException ex) {
        return problem(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(InvalidMaxBidException.class)
    ProblemDetail handleInvalidMaxBid(InvalidMaxBidException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(BidHistoryNotPublicException.class)
    ProblemDetail handleNotPublic(BidHistoryNotPublicException ex) {
        return problem(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(BidRateLimitExceededException.class)
    ProblemDetail handleRateLimit(BidRateLimitExceededException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }

    @ExceptionHandler(SellerCannotBidException.class)
    ProblemDetail handleSeller(SellerCannotBidException ex) {
        return problem(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(AuctionNotFoundException.class)
    ProblemDetail handleAuctionNotFound(AuctionNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(AuctionUnavailableException.class)
    ProblemDetail handleUnavailable(AuctionUnavailableException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    /** Dois pedidos simultâneos com a mesma chave: o banco só deixa um gravar, antes de o leilão saber de algum. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDuplicate(DataIntegrityViolationException ex) {
        return problem(HttpStatus.CONFLICT, "This bid is already being processed");
    }

    private static ProblemDetail problem(HttpStatus status, String message) {
        var detail = message != null ? message : status.getReasonPhrase();
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("message", detail);
        return problem;
    }
}
