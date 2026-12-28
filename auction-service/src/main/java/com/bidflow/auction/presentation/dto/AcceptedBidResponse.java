package com.bidflow.auction.presentation.dto;

import java.util.UUID;

/** @param previousLeaderId quem liderava no momento do aceite, e foi superado por este lance */
public record AcceptedBidResponse(UUID bidId, String title, String previousLeaderId) {
}
