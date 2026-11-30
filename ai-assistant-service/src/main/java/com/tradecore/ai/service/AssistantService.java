package com.tradecore.ai.service;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantContracts.ChatResponse;
import com.tradecore.ai.api.AssistantContracts.DocumentationReference;
import com.tradecore.ai.api.AssistantExceptions.AssistantUnavailableException;
import com.tradecore.ai.api.AssistantExceptions.InvalidToolInputException;
import com.tradecore.ai.api.AssistantExceptions.UnauthorizedDataAccessException;
import com.tradecore.ai.client.TradeCoreReadClient;
import com.tradecore.ai.config.AssistantProperties;
import com.tradecore.ai.rag.DocumentationRetriever;
import com.tradecore.ai.tool.TradeCoreTools;
import com.tradecore.ai.tool.TradeCoreTools.TradingSummary;
import com.tradecore.common.api.Contracts.AccountView;
import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.PositionView;
import com.tradecore.common.api.Contracts.SettlementView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.Side;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class AssistantService {
  private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
  private final AssistantModel model;
  private final TradeCoreReadClient client;
  private final FinancialReconciliationService reconciliation;
  private final DocumentationRetriever documentation;
  private final PromptGuard promptGuard;
  private final UserRateLimiter rateLimiter;
  private final SensitiveDataRedactor redactor;
  private final AssistantProperties properties;
  private final ExecutorService executor;

  public AssistantService(AssistantModel model, TradeCoreReadClient client,
                          FinancialReconciliationService reconciliation,
                          DocumentationRetriever documentation, PromptGuard promptGuard,
                          UserRateLimiter rateLimiter, SensitiveDataRedactor redactor,
                          AssistantProperties properties, ExecutorService executor) {
    this.model = model;
    this.client = client;
    this.reconciliation = reconciliation;
    this.documentation = documentation;
    this.promptGuard = promptGuard;
    this.rateLimiter = rateLimiter;
    this.redactor = redactor;
    this.properties = properties;
    this.executor = executor;
  }

  public ChatResponse chat(String question, CallerContext caller) {
    promptGuard.validate(question);
    rateLimiter.acquire(caller.username());
    String requestId = UUID.randomUUID().toString();
    long started = System.nanoTime();
    Future<GeneratedAnswer> future = executor.submit(() -> generate(question, caller));
    try {
      GeneratedAnswer generated = future.get(properties.getTimeout().toMillis(), TimeUnit.MILLISECONDS);
      long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
      log.info("ai_request completed requestId={} user={} durationMs={} model={} references={}",
          requestId, caller.username(), durationMs, properties.getModel(), generated.references().size());
      return new ChatResponse(redactor.redact(generated.answer()), generated.references(),
          requestId, Instant.now());
    } catch (TimeoutException exception) {
      future.cancel(true);
      log.warn("ai_request timed_out requestId={} user={} timeoutMs={}", requestId,
          caller.username(), properties.getTimeout().toMillis());
      throw new AssistantUnavailableException("The local AI model did not respond before the timeout", exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new AssistantUnavailableException("The AI request was interrupted", exception);
    } catch (ExecutionException exception) {
      Throwable cause = exception.getCause();
      if (cause instanceof RuntimeException runtime) throw runtime;
      throw new AssistantUnavailableException("The local AI model is unavailable", cause);
    }
  }

  private GeneratedAnswer generate(String question, CallerContext caller) {
    try {
      List<DocumentationReference> references = documentation.retrieve(question);
      String context = references.isEmpty() ? "No documentation excerpts were retrieved."
          : references.stream().map(reference -> "[" + reference.source() + "] " + reference.excerpt())
              .reduce((left, right) -> left + "\n" + right).orElse("");
      TradeCoreTools tools = new TradeCoreTools(client, reconciliation, caller);
      String suggestedAnswer = answerSuggestedQuestion(question, tools);
      if (suggestedAnswer != null) return new GeneratedAnswer(suggestedAnswer, references);
      String answer = model.answer(question, context, tools);
      if (answer == null || answer.isBlank()) {
        throw new AssistantUnavailableException("The local AI model returned an empty response");
      }
      return new GeneratedAnswer(answer, references);
    } catch (AssistantUnavailableException exception) {
      throw exception;
    } catch (InvalidToolInputException | UnauthorizedDataAccessException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new AssistantUnavailableException("The local AI model or a read-only data service is unavailable",
          exception);
    }
  }

  static String answerSuggestedQuestion(String question, TradeCoreTools tools) {
    String normalized = question.trim().toLowerCase(Locale.ROOT).replace('’', '\'');
    return switch (normalized) {
      case "explain my portfolio" ->
          portfolioAnswer(tools.getTradingSummary(), tools.getPortfolioPositions());
      case "why is my cash reserved?" ->
          reservedCashAnswer(tools.getAccountBalance(), tools.checkAccountConsistency(),
              tools.getOrderHistory());
      case "analyze my rejected orders" -> rejectedOrdersAnswer(tools.getOrderHistory().stream()
          .filter(order -> order.status() == OrderStatus.REJECTED).toList());
      case "summarize today's trades" -> todaysTradesAnswer(tools.getTradeHistory());
      case "explain settlement" -> settlementAnswer(tools.getSettlementHistory());
      case "check my account consistency" -> consistencyAnswer(tools.checkAccountConsistency());
      default -> null;
    };
  }

  private static String portfolioAnswer(List<TradingSummary> summaries,
                                        Map<UUID, List<PositionView>> positions) {
    if (summaries.isEmpty()) return "No authorized trading account was found for your user.";
    List<String> lines = new ArrayList<>();
    lines.add("Portfolio summary from live TradeCore data:");
    for (TradingSummary summary : summaries) {
      lines.add("Account " + summary.accountId() + ": available cash " + money(summary.availableCash())
          + ", reserved cash " + money(summary.reservedCash()) + ", " + summary.totalShares()
          + " shares (" + summary.reservedShares() + " reserved), " + summary.openOrders()
          + " open orders, and " + summary.settledTrades() + " of " + summary.executedTrades()
          + " executed trades settled.");
      List<PositionView> accountPositions = positions.getOrDefault(summary.accountId(), List.of());
      if (accountPositions.isEmpty()) {
        lines.add("Positions: none.");
      } else {
        accountPositions.forEach(position -> lines.add("Position " + position.instrumentId() + ": "
            + position.quantity() + " shares, " + position.reservedQuantity() + " reserved."));
      }
    }
    return String.join("\n", lines);
  }

  private static String reservedCashAnswer(List<AccountView> accounts,
      List<FinancialReconciliationService.ConsistencyReport> reports, List<OrderView> orders) {
    if (accounts.isEmpty()) return "No authorized trading account was found for your user.";
    Map<UUID, FinancialReconciliationService.ConsistencyReport> byAccount = reports.stream()
        .collect(java.util.stream.Collectors.toMap(
            FinancialReconciliationService.ConsistencyReport::accountId, report -> report));
    List<String> lines = new ArrayList<>();
    for (AccountView account : accounts) {
      var report = byAccount.get(account.id());
      lines.add("Account " + account.id() + " has " + money(account.reservedCash())
          + " reserved and " + money(account.availableCash()) + " available.");
      if (report == null) {
        lines.add("A consistency report is not available for this account.");
      } else if (report.consistent() && account.reservedCash().signum() == 0) {
        lines.add("No cash is currently reserved, and the account is consistent.");
      } else {
        lines.add("Live order reservations account for " + money(report.liveReservationCash())
            + "; orphaned cash is " + money(report.orphanedCash()) + ".");
        List<OrderView> activeBuyOrders = orders.stream()
            .filter(order -> order.accountId().equals(account.id()) && order.side() == Side.BUY)
            .filter(order -> order.status() == OrderStatus.ACCEPTED
                || order.status() == OrderStatus.PARTIALLY_FILLED)
            .toList();
        activeBuyOrders.forEach(order -> lines.add("Open BUY order " + order.id() + " has "
            + (order.quantity() - order.filledQuantity()) + " shares remaining at "
            + money(order.limitPrice()) + "."));
        if (!report.orphanedOrderIds().isEmpty()) {
          lines.add("Orders with orphaned reservations: " + report.orphanedOrderIds() + ".");
        }
        report.warnings().forEach(warning -> lines.add("Warning: " + warning + "."));
      }
    }
    return String.join("\n", lines);
  }

  private static String rejectedOrdersAnswer(List<OrderView> orders) {
    if (orders.isEmpty()) return "No rejected orders were found in your authorized order history.";
    List<String> lines = new ArrayList<>();
    lines.add("Rejected orders from live TradeCore data:");
    orders.forEach(order -> lines.add("Order " + order.id() + ": " + order.side() + " "
        + order.quantity() + " shares of " + order.instrumentId() + " at "
        + money(order.limitPrice()) + ". Reason: "
        + (order.rejectionReason() == null || order.rejectionReason().isBlank()
            ? "no rejection reason was recorded" : order.rejectionReason()) + "."));
    return String.join("\n", lines);
  }

  private static String todaysTradesAnswer(List<TradeView> trades) {
    LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
    List<TradeView> today = trades.stream().filter(trade -> trade.executedAt() != null
        && trade.executedAt().atZone(ZoneOffset.UTC).toLocalDate().equals(todayUtc)).toList();
    if (today.isEmpty()) return "No executed trades were found today (UTC).";
    List<String> lines = new ArrayList<>();
    lines.add("Today's executed trades (UTC) from live TradeCore data:");
    today.forEach(trade -> lines.add("Trade " + trade.id() + ": " + trade.quantity()
        + " shares of " + trade.instrumentId() + " at " + money(trade.price())
        + ", executed " + trade.executedAt() + "."));
    return String.join("\n", lines);
  }

  private static String settlementAnswer(List<SettlementView> settlements) {
    if (settlements.isEmpty()) return "No settlement records were found for your authorized trades.";
    List<String> lines = new ArrayList<>();
    lines.add("Settlement status from live TradeCore data:");
    settlements.forEach(settlement -> lines.add("Trade " + settlement.tradeId() + ": "
        + settlement.status() + (settlement.failureReason() == null
        || settlement.failureReason().isBlank() ? "." : " — " + settlement.failureReason() + ".")));
    return String.join("\n", lines);
  }

  private static String consistencyAnswer(
      List<FinancialReconciliationService.ConsistencyReport> reports) {
    if (reports.isEmpty()) return "No authorized trading account was found for your user.";
    List<String> lines = new ArrayList<>();
    for (var report : reports) {
      lines.add("Account " + report.accountId() + " is "
          + (report.consistent() ? "consistent." : "not consistent."));
      if (!report.orphanedOrderIds().isEmpty()) {
        lines.add("Orders with orphaned reservations: " + report.orphanedOrderIds() + ".");
      }
      if (!report.openOrdersWithoutReservation().isEmpty()) {
        lines.add("Open orders without reservations: " + report.openOrdersWithoutReservation() + ".");
      }
      if (!report.unsettledTradeIds().isEmpty()) {
        lines.add("Unsettled trades: " + report.unsettledTradeIds() + ".");
      }
      report.warnings().forEach(warning -> lines.add("Warning: " + warning + "."));
    }
    return String.join("\n", lines);
  }

  private static String money(BigDecimal amount) {
    return "$" + (amount == null ? "0" : amount.stripTrailingZeros().toPlainString());
  }

  private record GeneratedAnswer(String answer, List<DocumentationReference> references) {}
}
