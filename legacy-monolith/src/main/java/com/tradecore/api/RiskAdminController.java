package com.tradecore.api;

import com.tradecore.domain.*; import jakarta.validation.Valid; import org.springframework.transaction.annotation.Transactional; import org.springframework.web.bind.annotation.*; import java.util.UUID;

@RestController @RequestMapping("/api/admin/risk-limits")
public class RiskAdminController {
  private final AccountRepository accounts; private final RiskLimitRepository limits;
  public RiskAdminController(AccountRepository accounts,RiskLimitRepository limits){this.accounts=accounts;this.limits=limits;}
  @PutMapping("/{accountId}") @Transactional public void configure(@PathVariable UUID accountId,@Valid @RequestBody ApiModels.ConfigureRiskRequest request){accounts.findById(accountId).orElseThrow(()->new Exceptions.NotFound("Account not found"));RiskLimit limit=limits.findByAccountId(accountId).orElseGet(()->new RiskLimit(accountId,request.maxOrderQuantity(),request.maxOrderValue(),request.maxAccountExposure(),request.maxInstrumentExposure()));limit.configure(request.maxOrderQuantity(),request.maxOrderValue(),request.maxAccountExposure(),request.maxInstrumentExposure());limits.save(limit);}
}
