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
import com.tradecore.ai.tool.TradeCoreTools.AccountConsistencySummary;
import com.tradecore.ai.tool.TradeCoreTools.OrderSummary;
import com.tradecore.ai.tool.TradeCoreTools.PortfolioAcquisitionSummary;
import com.tradecore.ai.tool.TradeCoreTools.PortfolioPositionSummary;
import com.tradecore.ai.tool.TradeCoreTools.SettlementSummary;
import com.tradecore.ai.tool.TradeCoreTools.TradeSummary;
import com.tradecore.ai.tool.TradeCoreTools.TradingSummary;
import com.tradecore.common.api.Contracts.AccountView;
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
    TradeCoreTools tools = new TradeCoreTools(client, reconciliation, caller);
    GroundedAnswer grounded;
    try {
      grounded = prepareGroundedAnswer(question, tools);
    } catch (InvalidToolInputException | UnauthorizedDataAccessException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new AssistantUnavailableException("A read-only data service is unavailable", exception);
    }
    Future<GeneratedAnswer> future = executor.submit(() -> generate(question, tools, grounded));
    long timeoutMs = grounded == null ? properties.getTimeout().toMillis()
        : Math.min(properties.getTimeout().toMillis(), properties.getGroundedTimeout().toMillis());
    try {
      GeneratedAnswer generated = future.get(timeoutMs, TimeUnit.MILLISECONDS);
      long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
      log.info("ai_request completed requestId={} user={} durationMs={} model={} references={} fallback={}",
          requestId, caller.username(), durationMs, properties.getModel(), generated.references().size(),
          generated.fallback());
      return new ChatResponse(redactor.redact(generated.answer()), generated.references(),
          requestId, Instant.now());
    } catch (TimeoutException exception) {
      future.cancel(true);
      if (grounded != null) {
        log.warn("ai_request grounded_fallback requestId={} user={} timeoutMs={}", requestId,
            caller.username(), timeoutMs);
        return new ChatResponse(redactor.redact(grounded.fallbackAnswer()), List.of(), requestId,
            Instant.now());
      }
      log.warn("ai_request timed_out requestId={} user={} timeoutMs={}", requestId, caller.username(),
          timeoutMs);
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

  private GeneratedAnswer generate(String question, TradeCoreTools tools, GroundedAnswer grounded) {
    try {
      List<DocumentationReference> references = documentation.retrieve(question);
      String context = references.isEmpty() ? "No documentation excerpts were retrieved."
          : references.stream().map(reference -> "[" + reference.source() + "] " + reference.excerpt())
              .reduce((left, right) -> left + "\n" + right).orElse("");
      String suggestedAnswer = answerSuggestedQuestion(question, tools);
      if (suggestedAnswer != null) return new GeneratedAnswer(suggestedAnswer, references, false);
      if (grounded != null) context += "\n\n" + grounded.modelContext();
      String answer = model.answer(question, context, tools);
      if (answer == null || answer.isBlank()) {
        if (grounded != null) return new GeneratedAnswer(grounded.fallbackAnswer(), references, true);
        throw new AssistantUnavailableException("The local AI model returned an empty response");
      }
      if (grounded != null && !grounded.supports(answer)) {
        log.warn("ai_request model_answer_missing_grounded_facts");
        return new GeneratedAnswer(grounded.fallbackAnswer(), references, true);
      }
      return new GeneratedAnswer(answer, references, false);
    } catch (AssistantUnavailableException exception) {
      if (grounded != null) return new GeneratedAnswer(grounded.fallbackAnswer(), List.of(), true);
      throw exception;
    } catch (InvalidToolInputException | UnauthorizedDataAccessException exception) {
      throw exception;
    } catch (Exception exception) {
      if (grounded != null) {
        log.warn("ai_request model_failed_using_grounded_fallback cause={}",
            exception.getClass().getSimpleName());
        return new GeneratedAnswer(grounded.fallbackAnswer(), List.of(), true);
      }
      throw new AssistantUnavailableException("The local AI model or a read-only data service is unavailable",
          exception);
    }
  }

  private static GroundedAnswer prepareGroundedAnswer(String question, TradeCoreTools tools) {
    String normalized = normalize(question);
    if (isSuggestedQuestion(normalized)) return null;
    boolean asksAboutPosition = containsAny(normalized, "share", "position", "portfolio", "actions");
    boolean asksAboutAcquisition = containsAny(normalized, "acquir", "spend", "spent", "cost",
        "paid", "bought", "purchase", "money", "dépens", "achet");
    if (asksAboutPosition && asksAboutAcquisition) {
      List<PortfolioAcquisitionSummary> summaries = tools.getPortfolioAcquisitionSummary();
      String fallback = acquisitionAnswer(summaries);
      List<String> facts = summaries.stream()
          .filter(summary -> summary.currentPositionAcquisitionCost() != null)
          .flatMap(summary -> java.util.stream.Stream.of(Long.toString(summary.currentShares()),
              summary.currentPositionAcquisitionCost().stripTrailingZeros().toPlainString()))
          .toList();
      return grounded("getPortfolioAcquisitionSummary", fallback, facts);
    }
    if (containsAny(normalized, "cash", "balance", "reserv", "funds", "solde")) {
      List<AccountView> accounts = tools.getAccountBalance();
      String fallback = reservedCashAnswer(accounts, tools.checkAccountConsistency(),
          tools.getOrderHistory());
      List<String> facts = accounts.stream().flatMap(account -> java.util.stream.Stream.of(
          account.availableCash().stripTrailingZeros().toPlainString(),
          account.reservedCash().stripTrailingZeros().toPlainString())).toList();
      return grounded("getAccountBalance/checkAccountConsistency", fallback, facts);
    }
    if (containsAny(normalized, "consistency", "consistent", "reconcil", "cohérence")) {
      var reports = tools.checkAccountConsistency();
      return grounded("checkAccountConsistency", consistencyAnswer(reports),
          reports.stream().map(AccountConsistencySummary::accountReference).toList());
    }
    if (containsAny(normalized, "settlement", "settled", "règlement")) {
      List<SettlementSummary> settlements = tools.getSettlementHistory();
      return grounded("getSettlementHistory", settlementAnswer(settlements),
          settlements.stream().map(settlement -> settlement.tradeId().toString()).toList());
    }
    if (normalized.contains("order") || normalized.contains("ordre")) {
      List<OrderSummary> orders = tools.getOrderHistory();
      return grounded("getOrderHistory", orderHistoryAnswer(orders),
          orders.stream().map(order -> order.id().toString()).toList());
    }
    if (normalized.contains("trade") || normalized.contains("transaction")) {
      List<TradeSummary> trades = tools.getTradeHistory();
      return grounded("getTradeHistory", tradeHistoryAnswer(trades),
          trades.stream().map(trade -> trade.id().toString()).toList());
    }
    if (asksAboutPosition) {
      List<TradingSummary> summaries = tools.getTradingSummary();
      String fallback = portfolioAnswer(summaries, tools.getPortfolioPositions());
      return grounded("getTradingSummary/getPortfolioPositions", fallback,
          summaries.stream().map(summary -> Long.toString(summary.totalShares())).toList());
    }
    return null;
  }

  private static GroundedAnswer grounded(String toolName, String answer, List<String> requiredFacts) {
    String context = "[AUTHORIZED LIVE TOOL RESULT: " + toolName + "]\n"
        + "This result is authoritative and already answers the user's financial question. "
        + "Explain it directly and do not request another tool unless essential data is missing.\n"
        + answer;
    return new GroundedAnswer(context, answer, requiredFacts);
  }

  private static String normalize(String question) {
    return question.trim().toLowerCase(Locale.ROOT).replace('’', '\'');
  }

  private static boolean isSuggestedQuestion(String normalized) {
    return switch (normalized) {
      case "explain my portfolio", "why is my cash reserved?", "analyze my rejected orders",
           "summarize today's trades", "explain settlement", "check my account consistency" -> true;
      default -> false;
    };
  }

  private static boolean containsAny(String value, String... fragments) {
    for (String fragment : fragments) if (value.contains(fragment)) return true;
    return false;
  }

  private static String acquisitionAnswer(List<PortfolioAcquisitionSummary> summaries) {
    if (summaries.isEmpty()) return "No authorized portfolio positions were found for your user.";
    List<String> lines = new ArrayList<>();
    lines.add("Portfolio acquisition explanation from settled TradeCore ledger entries:");
    for (PortfolioAcquisitionSummary summary : summaries) {
      if (summary.currentPositionAcquisitionCost() != null) {
        lines.add("Account " + summary.accountReference() + " owns " + summary.currentShares()
            + " shares of " + summary.instrumentSymbol() + " because "
            + summary.purchaseTradeIds().size()
            + " settled BUY trades acquired " + summary.settledBoughtShares() + " shares. "
            + "The settled amount spent was " + money(summary.currentPositionAcquisitionCost())
            + " (" + money(summary.averagePurchasePrice()) + " per share). Purchase trades: "
            + summary.purchaseTradeIds() + ".");
      } else {
        lines.add("Account " + summary.accountReference() + " currently has "
            + summary.currentShares() + " shares of " + summary.instrumentSymbol()
            + ". Settled history shows " + summary.settledBoughtShares() + " shares bought for "
            + money(summary.grossPurchaseCost()) + " and " + summary.settledSoldShares()
            + " shares sold for " + money(summary.saleProceeds()) + ". The remaining position's exact "
            + "cost basis cannot be derived safely from these aggregate ledger entries.");
      }
    }
    lines.add("Rejected, cancelled and still-open orders are not counted as money spent.");
    return String.join("\n", lines);
  }

  static String answerSuggestedQuestion(String question, TradeCoreTools tools) {
    String normalized = normalize(question);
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
                                        List<PortfolioPositionSummary> positions) {
    if (summaries.isEmpty()) return "No authorized trading account was found for your user.";
    List<String> lines = new ArrayList<>();
    lines.add("Portfolio summary from live TradeCore data:");
    for (TradingSummary summary : summaries) {
      lines.add("Account " + summary.accountReference() + ": available cash "
          + money(summary.availableCash())
          + ", reserved cash " + money(summary.reservedCash()) + ", " + summary.totalShares()
          + " shares (" + summary.reservedShares() + " reserved), " + summary.openOrders()
          + " open orders, and " + summary.settledTrades() + " of " + summary.executedTrades()
          + " executed trades settled.");
      List<PortfolioPositionSummary> accountPositions = positions.stream()
          .filter(position -> position.accountId().equals(summary.accountId())).toList();
      if (accountPositions.isEmpty()) {
        lines.add("Positions: none.");
      } else {
        accountPositions.forEach(position -> lines.add("Position " + position.instrumentSymbol() + ": "
            + position.quantity() + " shares, " + position.reservedQuantity() + " reserved."));
      }
    }
    return String.join("\n", lines);
  }

  private static String reservedCashAnswer(List<AccountView> accounts,
      List<AccountConsistencySummary> reports, List<OrderSummary> orders) {
    if (accounts.isEmpty()) return "No authorized trading account was found for your user.";
    Map<UUID, AccountConsistencySummary> byAccount = reports.stream()
        .collect(java.util.stream.Collectors.toMap(AccountConsistencySummary::accountId,
            report -> report));
    List<String> lines = new ArrayList<>();
    for (AccountView account : accounts) {
      var report = byAccount.get(account.id());
      lines.add("Account " + account.accountNumber() + " has " + money(account.reservedCash())
          + " reserved and " + money(account.availableCash()) + " available.");
      if (report == null) {
        lines.add("A consistency report is not available for this account.");
      } else if (report.consistent() && account.reservedCash().signum() == 0) {
        lines.add("No cash is currently reserved, and the account is consistent.");
      } else {
        lines.add("Live order reservations account for " + money(report.liveReservationCash())
            + "; orphaned cash is " + money(report.orphanedCash()) + ".");
        List<OrderSummary> activeBuyOrders = orders.stream()
            .filter(order -> order.accountId().equals(account.id()) && order.side() == Side.BUY)
            .filter(order -> order.status() == OrderStatus.ACCEPTED
                || order.status() == OrderStatus.PARTIALLY_FILLED)
            .toList();
        activeBuyOrders.forEach(order -> lines.add("Open BUY order " + order.id() + " for "
            + order.instrumentSymbol() + " has " + (order.quantity() - order.filledQuantity())
            + " shares remaining at "
            + money(order.limitPrice()) + "."));
        if (!report.orphanedOrderIds().isEmpty()) {
          lines.add("Orders with orphaned reservations: " + report.orphanedOrderIds() + ".");
        }
        report.warnings().forEach(warning -> lines.add("Warning: " + warning + "."));
      }
    }
    return String.join("\n", lines);
  }

  private static String rejectedOrdersAnswer(List<OrderSummary> orders) {
    if (orders.isEmpty()) return "No rejected orders were found in your authorized order history.";
    List<String> lines = new ArrayList<>();
    lines.add("Rejected orders from live TradeCore data:");
    orders.forEach(order -> lines.add("Order " + order.id() + " for account "
        + order.accountReference() + ": " + order.side() + " " + order.quantity()
        + " shares of " + order.instrumentSymbol() + " at "
        + money(order.limitPrice()) + ". Reason: "
        + (order.rejectionReason() == null || order.rejectionReason().isBlank()
            ? "no rejection reason was recorded" : order.rejectionReason()) + "."));
    return String.join("\n", lines);
  }

  private static String orderHistoryAnswer(List<OrderSummary> orders) {
    if (orders.isEmpty()) return "No orders were found in your authorized order history.";
    List<String> lines = new ArrayList<>();
    lines.add("Order history from live TradeCore data:");
    orders.forEach(order -> lines.add("Order " + order.id() + " for account "
        + order.accountReference() + ": " + order.side() + " " + order.quantity()
        + " shares of " + order.instrumentSymbol() + " at "
        + money(order.limitPrice()) + ", status " + order.status()
        + (order.rejectionReason() == null || order.rejectionReason().isBlank()
            ? "." : ", reason " + order.rejectionReason() + ".")));
    return String.join("\n", lines);
  }

  private static String tradeHistoryAnswer(List<TradeSummary> trades) {
    if (trades.isEmpty()) return "No executed trades were found for your authorized accounts.";
    List<String> lines = new ArrayList<>();
    lines.add("Executed trades from live TradeCore data:");
    trades.forEach(trade -> lines.add("Trade " + trade.id() + ": " + trade.quantity()
        + " shares of " + trade.instrumentSymbol() + " at " + money(trade.price())
        + ", executed " + trade.executedAt() + "."));
    return String.join("\n", lines);
  }

  private static String todaysTradesAnswer(List<TradeSummary> trades) {
    LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
    List<TradeSummary> today = trades.stream().filter(trade -> trade.executedAt() != null
        && trade.executedAt().atZone(ZoneOffset.UTC).toLocalDate().equals(todayUtc)).toList();
    if (today.isEmpty()) return "No executed trades were found today (UTC).";
    List<String> lines = new ArrayList<>();
    lines.add("Today's executed trades (UTC) from live TradeCore data:");
    today.forEach(trade -> lines.add("Trade " + trade.id() + ": " + trade.quantity()
        + " shares of " + trade.instrumentSymbol() + " at " + money(trade.price())
        + ", executed " + trade.executedAt() + "."));
    return String.join("\n", lines);
  }

  private static String settlementAnswer(List<SettlementSummary> settlements) {
    if (settlements.isEmpty()) return "No settlement records were found for your authorized trades.";
    List<String> lines = new ArrayList<>();
    lines.add("Settlement status from live TradeCore data:");
    settlements.forEach(settlement -> lines.add("Trade " + settlement.tradeId() + " for "
        + settlement.instrumentSymbol() + ": " + settlement.status()
        + (settlement.failureReason() == null
        || settlement.failureReason().isBlank() ? "." : " — " + settlement.failureReason() + ".")));
    return String.join("\n", lines);
  }

  private static String consistencyAnswer(
      List<AccountConsistencySummary> reports) {
    if (reports.isEmpty()) return "No authorized trading account was found for your user.";
    List<String> lines = new ArrayList<>();
    for (var report : reports) {
      lines.add("Account " + report.accountReference() + " is "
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

  private record GroundedAnswer(String modelContext, String fallbackAnswer,
                                List<String> requiredFacts) {
    private boolean supports(String answer) {
      String canonical = answer.replace(",", "").replace(" ", "");
      return requiredFacts.stream().allMatch(canonical::contains);
    }
  }

  private record GeneratedAnswer(String answer, List<DocumentationReference> references,
                                 boolean fallback) {}
}
