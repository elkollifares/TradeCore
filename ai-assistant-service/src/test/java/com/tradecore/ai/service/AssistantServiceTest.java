package com.tradecore.ai.service;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantContracts.DocumentationReference;
import com.tradecore.ai.api.AssistantExceptions.AssistantUnavailableException;
import com.tradecore.ai.client.TradeCoreReadClient;
import com.tradecore.ai.config.AssistantProperties;
import com.tradecore.ai.rag.DocumentationRetriever;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;
import java.util.Set;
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
        .contains("Always ground claims", "Never invent identifiers or values", "read-only", "reference");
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

  private AssistantService service(AssistantModel model, DocumentationRetriever documentation,
                                   AssistantProperties properties) {
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    FinancialReconciliationService reconciliation = new FinancialReconciliationService();
    return new AssistantService(model, client, reconciliation, documentation,
        new PromptGuard(properties), new UserRateLimiter(properties), new SensitiveDataRedactor(),
        properties, executor);
  }

  private static CallerContext caller() {
    return new CallerContext("buyer", "Bearer test", Set.of("ROLE_USER", "ROLE_TRADER"));
  }
}
