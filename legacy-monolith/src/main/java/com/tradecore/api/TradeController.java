package com.tradecore.api;

import com.tradecore.domain.*; import com.tradecore.security.AccessControl; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*; import java.util.*;

@RestController @RequestMapping("/api/trades")
public class TradeController {
  private final TradeRepository trades; private final AccessControl access;
  public TradeController(TradeRepository trades,AccessControl access){this.trades=trades;this.access=access;}
  @GetMapping public List<ApiModels.TradeResponse> history(@RequestParam UUID accountId,Authentication auth){access.account(accountId,auth);return trades.findByBuyerAccountIdOrSellerAccountIdOrderByCreatedAtDesc(accountId,accountId).stream().map(ApiModels.TradeResponse::from).toList();}
}
