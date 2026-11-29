package com.tradecore.settlement;

import com.tradecore.api.Exceptions;
import com.tradecore.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
public class SettlementService {
  private final SettlementRepository settlements;
  public SettlementService(SettlementRepository settlements){this.settlements=settlements;}
  @Transactional(readOnly=true) public Settlement getForTrade(UUID tradeId){return settlements.findByTradeId(tradeId).orElseThrow(()->new Exceptions.NotFound("Settlement not found"));}
}
