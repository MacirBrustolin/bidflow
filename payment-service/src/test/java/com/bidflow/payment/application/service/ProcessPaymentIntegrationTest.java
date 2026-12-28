package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.CreatePaymentCommand;
import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.dto.ProcessPaymentCommand;
import com.bidflow.payment.application.port.in.CreatePaymentFromOrderUseCase;
import com.bidflow.payment.application.port.in.ProcessPaymentUseCase;
import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.application.port.out.PaymentGatewayPort.GatewayChargeResult;
import com.bidflow.payment.domain.model.Payment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Usa um Postgres de verdade, porque o que importa aqui é o que fica gravado quando cada transação termina.
 */
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.cloud.config.enabled=false",
        // O Kafka não participa: o evento fica no outbox
        "spring.kafka.bootstrap-servers=localhost:1",
        "logging.level.org.apache.kafka=OFF",
        "bidflow.outbox.poll-interval-ms=3600000"
})
@Testcontainers(disabledWithoutDocker = true)
class ProcessPaymentIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    CreatePaymentFromOrderUseCase createPayment;
    @Autowired
    ProcessPaymentUseCase processPayment;
    @Autowired
    JdbcTemplate jdbc;
    @MockitoBean
    PaymentGatewayPort gateway;

    private PaymentView payment;

    @BeforeEach
    void createPayment() {
        payment = createPayment.create(new CreatePaymentCommand(
                UUID.randomUUID(), UUID.randomUUID(), "buyer-1", "seller-1", new BigDecimal("50.00")));
    }

    private PaymentView confirm() {
        return processPayment.process(new ProcessPaymentCommand(payment.id(), "buyer-1", false));
    }

    private String status() {
        return jdbc.queryForObject("select status from payments where id = ?", String.class, payment.id());
    }

    private List<String> publishedEvents() {
        return jdbc.queryForList(
                "select payload::json ->> 'eventType' from outbox_messages where message_key = ? order by position",
                String.class, payment.orderId().toString());
    }

    @Test
    void doisCliquesCobramUmaVezSo() {
        var charges = new AtomicInteger();
        var secondClick = new CompletableFuture<Throwable>();
        // O segundo clique chega enquanto a primeira cobrança espera a resposta do gateway
        when(gateway.charge(any())).thenAnswer(call -> {
            if (charges.incrementAndGet() == 1) {
                CompletableFuture.runAsync(this::confirm)
                        .handle((ok, error) -> secondClick.complete(error)).join();
            }
            return GatewayChargeResult.success("ref-" + charges.get());
        });

        var result = confirm();

        assertThat(charges).hasValue(1);
        assertThat(secondClick.join()).hasRootCauseInstanceOf(IllegalStateException.class);
        assertThat(result.gatewayReference()).isEqualTo("ref-1");
        assertThat(publishedEvents()).containsExactly("PAYMENT_COMPLETED");
    }

    @Test
    void umaRecusaFicaGravadaEAvisaOsOutrosServicos() {
        when(gateway.charge(any())).thenReturn(GatewayChargeResult.failure("Cartão recusado"));

        assertThatThrownBy(this::confirm).hasMessage("Cartão recusado");

        assertThat(status()).isEqualTo("FAILED");
        assertThat(publishedEvents()).containsExactly("PAYMENT_FAILED");
    }

    @Test
    void depoisDeUmaRecusaDaParaTentarDeNovo() {
        when(gateway.charge(any()))
                .thenReturn(GatewayChargeResult.failure("Cartão recusado"))
                .thenReturn(GatewayChargeResult.success("ref-2"));
        assertThatThrownBy(this::confirm).hasMessage("Cartão recusado");

        confirm();

        assertThat(status()).isEqualTo("SUCCEEDED");
        assertThat(publishedEvents()).containsExactly("PAYMENT_FAILED", "PAYMENT_COMPLETED");
    }

    /**
     * Sem resposta não é recusa: o gateway pode ter cobrado. A nova tentativa usa a mesma chave, para ele reconhecer.
     */
    @Test
    void semRespostaDoGateway_repeteComAMesmaChave() {
        var keys = new ArrayList<String>();
        when(gateway.charge(any())).thenAnswer(call -> {
            keys.add(call.<Payment>getArgument(0).chargeKey());
            if (keys.size() == 1) {
                throw new UncheckedIOException(new IOException("tempo esgotado"));
            }
            return keys.size() == 2 ? GatewayChargeResult.failure("Cartão recusado") : GatewayChargeResult.success("ref");
        });

        assertThatThrownBy(this::confirm).isInstanceOf(UncheckedIOException.class);
        assertThat(status()).isEqualTo("PROCESSING");
        assertThatThrownBy(this::confirm).hasMessage("Payment is already being processed");

        jdbc.update("update payments set processing_started_at = now() - interval '2 minutes' where id = ?", payment.id());
        assertThatThrownBy(this::confirm).hasMessage("Cartão recusado");
        assertThat(keys.get(1)).as("mesma tentativa").isEqualTo(keys.get(0));

        confirm();
        assertThat(keys.get(2)).as("tentativa nova, depois da recusa").isNotEqualTo(keys.get(1));
        assertThat(keys).hasSize(3);
    }
}
