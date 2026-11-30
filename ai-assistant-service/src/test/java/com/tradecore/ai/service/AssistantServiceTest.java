package com.tradecore.ai.service;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantContracts.DocumentationReference;
import com.tradecore.ai.api.AssistantExceptions.AssistantUnavailableException;
import com.tradecore.ai.client.TradeCoreReadClient;
import com.tradecore.ai.client.TradeCoreReadClient.InstrumentView;
import com.tradecore.ai.config.AssistantProperties;
import com.tradecore.ai.rag.DocumentationRetriever;
import com.tradecore.common.api.Contracts.AccountView;
import com.tradecore.common.api.Contracts.PositionView;
import com.tradecore.common.api.Contracts.ReconciliationView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.Contracts.TransactionView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssistantServiceTest {
  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

  @AfterEach
  void closeExecutor() {
    executor.close();
  }

  @Test
  void returnsGroundedModelAnswerAndDocumentationReferences() {
    AssistantModel model = mock(AssistantModel.class);
    DocumentationReference reference = new DocumentationReference("docs/ARCHITECTURE.md",
        "Settlement is eventual and idempotent.", 0.9);
    AssistantService service = service(model, question -> List.of(reference), new AssistantProperties());
    when(model.answer(eq("Explain the architecture"), any(), any())).thenReturn("Grounded answer");

    var response = service.chat("Explain the architecture", caller());

    assertThat(response.answer()).isEqualTo("Grounded answer");
    assertThat(response.references()).containsExactly(reference);
    ArgumentCaptor<String> context = ArgumentCaptor.forClass(String.class);
    verify(model).answer(eq("Explain the architecture"), context.capture(), any());
    assertThat(context.getValue()).contains("docs/ARCHITECTURE.md", "eventual");
  }

  @Test
  void convertsModelTimeoutIntoServiceUnavailable() {
    AssistantProperties properties = new AssistantProperties();
    properties.setTimeout(Duration.ofMillis(20));
    AssistantModel model = mock(AssistantModel.class);
    when(model.answer(any(), any(), any())).thenAnswer(invocation -> {
      Thread.sleep(200);
      return "late";
    });

    assertThatThrownBy(() -> service(model, question -> List.of(), properties)
        .chat("Explain an unusual scenario", caller()))
        .isInstanceOf(AssistantUnavailableException.class)
        .hasMessageContaining("timeout");
  }

  @Test
  void redactsJwtLikeContentFromModelOutput() {
    AssistantModel model = mock(AssistantModel.class);
    when(model.answer(any(), any(), any())).thenReturn(
        "token eyJabcdefghijklmno.abcdefghijklmno.abcdefghijklmno");

    var response = service(model, question -> List.of(), new AssistantProperties())
        .chat("Explain a custom scenario", caller());

    assertThat(response.answer()).contains("[REDACTED_TOKEN]").doesNotContain("eyJ");
  }

  @Test
  void systemPromptRequiresGroundedNonFabricatedAnswers() {
    assertThat(SpringAiAssistantModel.systemPrompt("reference"))
        .contains("Always ground claims", "Never invent identifiers or values", "read-only", "reference",
            "accountReference/accountNumber", "instrumentSymbol");
  }

  @Test
  void disablesLengthyThinkingOnlyForQwen3Models() {
    assertThat(SpringAiAssistantModel.userPrompt("Explain my cash", "qwen3:0.6b"))
        .isEqualTo("Explain my cash\n/no_think");
    assertThat(SpringAiAssistantModel.userPrompt("Explain my cash", "llama3.2"))
        .isEqualTo("Explain my cash");
  }

  @Test
  void answersSuggestedQuestionsDirectlyFromLiveDataWithoutCallingTheModel() {
    AssistantModel model = mock(AssistantModel.class);

    var response = service(model, question -> List.of(), new AssistantProperties())
        .chat("Explain my portfolio", caller());

    assertThat(response.answer()).contains("No authorized trading account");
    verify(model, never()).answer(any(), any(), any());
  }

  @Test
  void givesCustomAcquisitionQuestionToModelWithAuthoritativeLiveContext() {
    AssistantModel model = mock(AssistantModel.class);
    TradeCoreReadClient client = acquisitionClient();
    when(model.answer(any(), any(), any())).thenReturn("You own 20 shares and spent $2,000.");

    var response = service(model, client, question -> List.of(), new AssistantProperties())
        .chat("Why do I have 20 shares and how much money did I spend to acquire them?", caller());

    assertThat(response.answer()).isEqualTo("You own 20 shares and spent $2,000.");
    ArgumentCaptor<String> context = ArgumentCaptor.forClass(String.class);
    verify(model).answer(any(), context.capture(), any());
    assertThat(context.getValue()).contains("AUTHORIZED LIVE TOOL RESULT", "20 shares",
        "DEMO-BUY-001", "ACME", "settled amount spent was $2000", "$100 per share")
        .doesNotContain(instrumentId().toString());
  }

  @Test
  void returnsDeterministicLiveAnswerWhenModelTimesOutOnAcquisitionQuestion() {
    AssistantProperties properties = new AssistantProperties();
    properties.setGroundedTimeout(Duration.ofMillis(20));
    AssistantModel model = mock(AssistantModel.class);
    when(model.answer(any(), any(), any())).thenAnswer(invocation -> {
      Thread.sleep(200);
      return "late";
    });

    var response = service(model, acquisitionClient(), question -> List.of(), properties)
        .chat("Why do I have 20 shares and how much money did I spend to acquire them?", caller());

    assertThat(response.answer()).contains("DEMO-BUY-001", "ACME", "20 shares", "$2000",
        "$100 per share")
        .doesNotContain(instrumentId().toString())
        .contains("Rejected, cancelled and still-open orders are not counted");
  }

  @Test
  void groundsCustomCashWordingAndFallsBackWithoutGatewayTimeout() {
    AssistantProperties properties = new AssistantProperties();
    properties.setGroundedTimeout(Duration.ofMillis(20));
    AssistantModel model = mock(AssistantModel.class);
    when(model.answer(any(), any(), any())).thenAnswer(invocation -> {
      Thread.sleep(200);
      return "late";
    });
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    UUID accountId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    CallerContext caller = caller();
    when(client.accounts(caller)).thenReturn(List.of(
        new AccountView(accountId, "DEMO-BUY-001", new BigDecimal("997000"), BigDecimal.ZERO)));
    when(client.reconciliation(accountId)).thenReturn(new ReconciliationView(
        true, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0));

    var response = service(model, client, question -> List.of(), properties)
        .chat("How much available cash is in my account?", caller);

    assertThat(response.answer()).contains("DEMO-BUY-001", "$997000 available",
        "No cash is currently reserved").doesNotContain(accountId.toString());
  }

  private AssistantService service(AssistantModel model, DocumentationRetriever documentation,
                                   AssistantProperties properties) {
    return service(model, mock(TradeCoreReadClient.class), documentation, properties);
  }

  private AssistantService service(AssistantModel model, TradeCoreReadClient client,
                                   DocumentationRetriever documentation,
                                   AssistantProperties properties) {
    FinancialReconciliationService reconciliation = new FinancialReconciliationService();
    return new AssistantService(model, client, reconciliation, documentation,
        new PromptGuard(properties), new UserRateLimiter(properties), new SensitiveDataRedactor(),
        properties, executor);
  }

  private static TradeCoreReadClient acquisitionClient() {
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    UUID accountId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    UUID instrumentId = instrumentId();
    UUID firstTradeId = UUID.fromString("63c3e6b6-b106-4002-8b53-5424518bfbb1");
    UUID secondTradeId = UUID.fromString("2e0efac2-3aef-4e34-aac4-a58b57918ad3");
    CallerContext caller = caller();
    Instant now = Instant.now();
    when(client.accounts(caller)).thenReturn(List.of(
        new AccountView(accountId, "DEMO-BUY-001", new BigDecimal("997000"), new BigDecimal("1000"))));
    when(client.instruments(caller)).thenReturn(List.of(new InstrumentView(instrumentId, "ACME")));
    when(client.positions(caller, accountId)).thenReturn(List.of(new PositionView(instrumentId, 20, 0)));
    when(client.trades(caller, accountId)).thenReturn(List.of(
        new TradeView(firstTradeId, UUID.randomUUID(), UUID.randomUUID(), instrumentId, 10,
            new BigDecimal("100"), now),
        new TradeView(secondTradeId, UUID.randomUUID(), UUID.randomUUID(), instrumentId, 10,
            new BigDecimal("100"), now)));
    when(client.transactions(caller, accountId)).thenReturn(List.of(
        new TransactionView(UUID.randomUUID(), accountId, firstTradeId, "TRADE_BUY",
            new BigDecimal("-1000"), 10, now),
        new TransactionView(UUID.randomUUID(), accountId, secondTradeId, "TRADE_BUY",
            new BigDecimal("-1000"), 10, now)));
    return client;
  }

  private static UUID instrumentId() {
    return UUID.fromString("11111111-1111-1111-1111-111111111111");
  }

  private static CallerContext caller() {
    return new CallerContext("buyer", "Bearer test", Set.of("ROLE_USER", "ROLE_TRADER"));
  }
}
