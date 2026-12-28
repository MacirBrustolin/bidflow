package com.bidflow.bid.application.port.in;

import com.bidflow.bid.application.dto.PlaceBidCommand;
import com.bidflow.bid.application.dto.PlaceBidResult;

public interface PlaceBidUseCase {

    PlaceBidResult place(PlaceBidCommand command);
}
