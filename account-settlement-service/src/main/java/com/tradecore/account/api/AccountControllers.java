package com.tradecore.account.api;

import com.tradecore.account.service.FinancialService; import com.tradecore.common.api.Contracts.*; import jakarta.validation.Valid; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*; import java.util.*;

public final class AccountControllers {private AccountControllers(){}
  @RestController @RequestMapping("/internal") public static class Internal {
    private final FinancialService service; public Internal(FinancialService service){this.service=service;}
    @GetMapping("/accounts/{accountId}/snapshot") public AccountSnapshot snapshot(@PathVariable UUID accountId,@RequestParam UUID instrumentId){return service.snapshot(accountId,instrumentId);}
    @PostMapping("/reservations") public ReservationResult reserve(@Valid @RequestBody ReservationRequest request){return service.reserve(request);}
    @PostMapping("/reservations/release") public void release(@Valid @RequestBody ReleaseReservationRequest request){service.release(request);}
    @GetMapping("/accounts/{accountId}/reconciliation") public ReconciliationView reconcile(@PathVariable UUID accountId){return service.reconcile(accountId);}
    @GetMapping("/accounts/{accountId}/reservations") public List<ReservationView> reservations(@PathVariable UUID accountId){return service.reservations(accountId);}
  }
  @RestController @RequestMapping("/api/accounts") public static class Public {
    private final FinancialService service; public Public(FinancialService service){this.service=service;}
    @GetMapping public List<AccountView> mine(Authentication auth){return service.accounts(auth.getName());}
    @GetMapping("/references") public List<AccountReferenceView> references(Authentication auth){boolean privileged=auth.getAuthorities().stream().anyMatch(authority->authority.getAuthority().equals("ROLE_ADMIN")||authority.getAuthority().equals("ROLE_RISK_MANAGER"));return service.accountReferences(auth.getName(),privileged);}
    @GetMapping("/{id}/positions") public List<PositionView> positions(@PathVariable UUID id,Authentication auth){return service.positions(id,auth.getName());}
    @GetMapping("/{id}/transactions") public List<TransactionView> history(@PathVariable UUID id,Authentication auth){return service.history(id,auth.getName());}
  }
  @RestController @RequestMapping("/api/settlements") public static class Settlements {
    private final FinancialService service; public Settlements(FinancialService service){this.service=service;}
    @GetMapping public List<SettlementView> list(){return service.settlements();}
    @GetMapping("/reconciliation/{accountId}") public ReconciliationView reconcile(@PathVariable UUID accountId){return service.reconcile(accountId);}
  }
}
