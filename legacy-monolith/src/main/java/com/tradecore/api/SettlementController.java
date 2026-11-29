package com.tradecore.api;

import com.tradecore.domain.*; import com.tradecore.security.AccessControl; import com.tradecore.settlement.SettlementService; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*; import java.util.UUID;

@RestController @RequestMapping("/api/settlements")
public class SettlementController {
  private final SettlementService settlements; private final TradeRepository trades; private final AccessControl access;
  public SettlementController(SettlementService settlements,TradeRepository trades,AccessControl access){this.settlements=settlements;this.trades=trades;this.access=access;}
  @GetMapping("/trades/{tradeId}") public ApiModels.SettlementResponse get(@PathVariable UUID tradeId,Authentication auth){Trade trade=trades.findById(tradeId).orElseThrow(()->new Exceptions.NotFound("Trade not found"));try{access.account(trade.getBuyerAccountId(),auth);}catch(Exceptions.Forbidden e){access.account(trade.getSellerAccountId(),auth);}return ApiModels.SettlementResponse.from(settlements.getForTrade(tradeId));}
}
