package com.bidflow.bid.infrastructure.scheduling;

import com.bidflow.bid.application.port.in.RecoverPendingBidsUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Um adaptador de entrada, como o controller: aqui quem chama o caso de uso é o relógio. Com várias réplicas, duas podem
 * pegar o mesmo lance, e isso não causa problema, porque a saga pode ser repetida.
 */
@Component
public class PendingBidScheduler {

    private final RecoverPendingBidsUseCase recoverPendingBids;

    public PendingBidScheduler(RecoverPendingBidsUseCase recoverPendingBids) {
        this.recoverPendingBids = recoverPendingBids;
    }

    @Scheduled(fixedDelayString = "${bidflow.bid.recovery-interval-ms:5000}")
    void recover() {
        recoverPendingBids.recover();
    }
}
