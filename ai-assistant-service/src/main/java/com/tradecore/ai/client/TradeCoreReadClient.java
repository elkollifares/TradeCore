package com.tradecore.ai.client;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.common.api.Contracts.AccountView;
import com.tradecore.common.api.Contracts.AccountReferenceView;
import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.PositionView;
import com.tradecore.common.api.Contracts.ReconciliationView;
import com.tradecore.common.api.Contracts.ReservationView;
import com.tradecore.common.api.Contracts.SettlementView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.Contracts.TransactionView;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Component
public class TradeCoreReadClient {
  private final RestClient trading;
  private final RestClient accounts;
  private final RestClient risk;
  private final String internalKey;

  public TradeCoreReadClient(
      @Value("${services.trading-url}") String tradingUrl,
      @Value("${services.account-url}") String accountUrl,
      @Value("${services.risk-url}") String riskUrl,
      @Value("${security.internal-key}") String internalKey) {
    this.trading = client(tradingUrl);
    this.accounts = client(accountUrl);
    this.risk = client(riskUrl);
    this.internalKey = internalKey;
  }

  public List<AccountView> accounts(CallerContext caller) {
    return getList(accounts, "/api/accounts", caller, new ParameterizedTypeReference<>() {});
  }

  public List<AccountReferenceView> accountReferences(CallerContext caller) {
    return getList(accounts, "/api/accounts/references", caller,
        new ParameterizedTypeReference<>() {});
  }

  public List<PositionView> positions(CallerContext caller, UUID accountId) {
    return getList(accounts, "/api/accounts/{id}/positions", caller,
        new ParameterizedTypeReference<>() {}, accountId);
  }

  public List<TransactionView> transactions(CallerContext caller, UUID accountId) {
    return getList(accounts, "/api/accounts/{id}/transactions", caller,
        new ParameterizedTypeReference<>() {}, accountId);
  }

  public List<OrderView> orders(CallerContext caller, UUID accountId) {
    List<OrderView> result = trading.get().uri(uri -> uri.path("/api/orders").queryParam("accountId", accountId).build())
        .header(HttpHeaders.AUTHORIZATION, caller.authorizationHeader()).retrieve()
        .body(new ParameterizedTypeReference<>() {});
    return result == null ? List.of() : List.copyOf(result);
  }

  public OrderView order(CallerContext caller, UUID orderId) {
    return trading.get().uri("/api/orders/{id}", orderId)
        .header(HttpHeaders.AUTHORIZATION, caller.authorizationHeader()).retrieve()
        .body(OrderView.class);
  }

  public List<TradeView> trades(CallerContext caller, UUID accountId) {
    List<TradeView> result = trading.get().uri(uri -> uri.path("/api/trades").queryParam("accountId", accountId).build())
        .header(HttpHeaders.AUTHORIZATION, caller.authorizationHeader()).retrieve()
        .body(new ParameterizedTypeReference<>() {});
    return result == null ? List.of() : List.copyOf(result);
  }

  public List<SettlementView> settlements(CallerContext caller) {
    return getList(accounts, "/api/settlements", caller, new ParameterizedTypeReference<>() {});
  }

  public List<InstrumentView> instruments(CallerContext caller) {
    return getList(trading, "/api/instruments", caller, new ParameterizedTypeReference<>() {});
  }

  public List<RiskExposure> exposures(CallerContext caller) {
    return getList(risk, "/api/risk/exposures", caller, new ParameterizedTypeReference<>() {});
  }

  public ReconciliationView reconciliation(UUID accountId) {
    return accounts.get().uri("/internal/accounts/{id}/reconciliation", accountId)
        .header("X-Internal-Service-Key", internalKey).retrieve().body(ReconciliationView.class);
  }

  public List<ReservationView> reservations(UUID accountId) {
    List<ReservationView> result = accounts.get().uri("/internal/accounts/{id}/reservations", accountId)
        .header("X-Internal-Service-Key", internalKey).retrieve()
        .body(new ParameterizedTypeReference<>() {});
    return result == null ? List.of() : List.copyOf(result);
  }

  private static <T> List<T> getList(RestClient client, String path, CallerContext caller,
                                     ParameterizedTypeReference<List<T>> type, Object... variables) {
    List<T> result = client.get().uri(path, variables)
        .header(HttpHeaders.AUTHORIZATION, caller.authorizationHeader()).retrieve().body(type);
    return result == null ? List.of() : List.copyOf(result);
  }

  private static RestClient client(String baseUrl) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(2));
    requestFactory.setReadTimeout(Duration.ofSeconds(8));
    return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
  }

  public record InstrumentView(UUID id, String symbol) {}
  public record RiskExposure(UUID accountId, UUID instrumentId, long netQuantity,
                             BigDecimal grossNotional) {}
}
