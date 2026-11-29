package com.tradecore.api;

import com.tradecore.account.AccountService; import com.tradecore.domain.PositionRepository; import com.tradecore.security.AccessControl; import jakarta.validation.Valid; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*; import java.util.*;

@RestController @RequestMapping("/api/accounts")
public class AccountController {
  private final AccountService service; private final AccessControl access; private final PositionRepository positions;
  public AccountController(AccountService service,AccessControl access,PositionRepository positions){this.service=service;this.access=access;this.positions=positions;}
  @PostMapping public ApiModels.AccountResponse create(Authentication auth,@Valid @RequestBody ApiModels.CreateAccountRequest request){return ApiModels.AccountResponse.from(service.create(auth.getName(),request));}
  @GetMapping public List<ApiModels.AccountResponse> mine(Authentication auth){return service.mine(auth.getName()).stream().map(ApiModels.AccountResponse::from).toList();}
  @GetMapping("/{id}") public ApiModels.AccountResponse get(@PathVariable UUID id,Authentication auth){access.account(id,auth);return ApiModels.AccountResponse.from(service.get(id));}
  @GetMapping("/{id}/positions") public List<ApiModels.PositionResponse> positions(@PathVariable UUID id,Authentication auth){access.account(id,auth);return positions.findByAccountId(id).stream().map(ApiModels.PositionResponse::from).toList();}
}
