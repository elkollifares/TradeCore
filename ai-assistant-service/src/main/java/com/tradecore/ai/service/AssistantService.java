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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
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

  private record GeneratedAnswer(String answer, List<DocumentationReference> references) {}
}
