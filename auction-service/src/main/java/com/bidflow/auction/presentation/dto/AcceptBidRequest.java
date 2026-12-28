package com.bidflow.auction.presentation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * @param bidId identifica o lance quando o pedido se repete. É opcional porque, durante uma atualização, a versão
 *              anterior do bid-service ainda não o envia.
 * @param bidderUsername aparece no pedido e nos avisos do vencedor. Opcional pelo mesmo motivo.
 */
public record AcceptBidRequest(
        UUID bidId,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @NotBlank String bidderId,
        String bidderUsername
) {
}
