package com.bidflow.payment.application.port.out;

import java.util.function.Supplier;

/**
 * Deixa o caso de uso dizer onde cada transação começa e termina, sem conhecer o Spring nem o banco.
 */
public interface TransactionPort {

    <T> T inTransaction(Supplier<T> work);
}
