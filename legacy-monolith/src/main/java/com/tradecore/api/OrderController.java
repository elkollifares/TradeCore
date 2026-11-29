package com.tradecore.api;

import com.tradecore.domain.*; import com.tradecore.order.OrderService; import com.tradecore.security.AccessControl; import jakarta.validation.Valid; import org.springframework.data.domain.*; import org.springframework.data.web.PageableDefault; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*; import java.util.*;

@RestController @RequestMapping("/api/orders")
public class OrderController {
  private final OrderService service; private final AccessControl access;
  public OrderController(OrderService service,AccessControl access){this.service=service;this.access=access;}
  @PostMapping public ApiModels.OrderResponse submit(@Valid @RequestBody ApiModels.OrderRequest request,Authentication auth){access.account(request.accountId(),auth);return ApiModels.OrderResponse.from(service.submit(request));}
  @GetMapping("/{id}") public ApiModels.OrderResponse get(@PathVariable UUID id,Authentication auth){TradingOrder order=service.get(id);access.account(order.getAccountId(),auth);return ApiModels.OrderResponse.from(order);}
  @GetMapping public Page<ApiModels.OrderResponse> search(@RequestParam(required=false)UUID accountId,@RequestParam(required=false)Types.OrderStatus status,@PageableDefault(size=50)Pageable page,Authentication auth){if(accountId!=null){access.account(accountId,auth);return service.byAccount(accountId,page).map(ApiModels.OrderResponse::from);}if(status!=null&&auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")||a.getAuthority().equals("ROLE_RISK_MANAGER")))return service.byStatus(status,page).map(ApiModels.OrderResponse::from);throw new IllegalArgumentException("accountId is required");}
  @PostMapping("/{id}/cancel") public ApiModels.OrderResponse cancel(@PathVariable UUID id,Authentication auth){TradingOrder existing=service.get(id);access.account(existing.getAccountId(),auth);return ApiModels.OrderResponse.from(service.cancel(id));}
}
