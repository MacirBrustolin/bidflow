package com.bidflow.bid.application.port.in;

public interface RecoverPendingBidsUseCase {

    /** Termina os lances que ficaram sem resposta, ou cujo serviço caiu no meio do caminho. */
    void recover();
}
