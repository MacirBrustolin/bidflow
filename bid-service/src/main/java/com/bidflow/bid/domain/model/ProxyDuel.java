package com.bidflow.bid.domain.model;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A disputa entre os valores máximos. Vence o maior, pagando um incremento acima do segundo. No empate, vence quem
 * definiu primeiro.
 */
public final class ProxyDuel {

    private static final Comparator<ProxyBid> STRONGEST_FIRST =
            Comparator.comparing(ProxyBid::maxAmount).reversed().thenComparing(ProxyBid::setAt);

    private ProxyDuel() {
    }

    /**
     * O próximo lance automático, já no valor em que a disputa se resolve, sem subir de incremento em incremento.
     *
     * @return vazio se ninguém mais pode cobrir o líder
     */
    public static Optional<Bid> nextBid(Auction auction, List<ProxyBid> proxies) {
        if (!auction.isLive() || auction.leadingBidderId() == null) {
            return Optional.empty();
        }
        var minimum = auction.minimumNextBid();
        var able = proxies.stream()
                .filter(proxy -> proxy.canPay(minimum))
                .sorted(STRONGEST_FIRST)
                .toList();
        var challenger = able.stream()
                .filter(proxy -> !proxy.bidderId().equals(auction.leadingBidderId()))
                .findFirst();
        if (challenger.isEmpty()) {
            return Optional.empty();
        }

        var strongest = able.getFirst();
        BigDecimal target;
        if (strongest.equals(challenger.get())) {
            // Vai vencer: basta passar um incremento do limite do segundo, se houver
            target = able.size() > 1 ? able.get(1).maxAmount().add(auction.increment()) : minimum;
        } else {
            // O líder vai cobrir. O lance deixa espaço para ele responder dentro do limite dele.
            target = strongest.maxAmount().subtract(auction.increment());
        }
        return Optional.of(Bid.automatic(challenger.get(), target.max(minimum).min(challenger.get().maxAmount())));
    }
}
