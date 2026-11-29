package com.tradecore.ai.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class AssistantContracts {
  private AssistantContracts() {}

  public record ChatRequest(@NotBlank @Size(max = 2000) String message) {}

  public record ChatResponse(String answer, List<DocumentationReference> references,
                             String requestId, Instant generatedAt) {}

  public record DocumentationReference(String source, String excerpt, double score) {}

  public record AssistantStatus(String model, boolean ragEnabled, boolean readOnly) {}

  public record CallerContext(String username, String authorizationHeader, Set<String> roles) {
    public boolean hasAnyRole(String... expected) {
      for (String role : expected) {
        if (roles.contains(role) || roles.contains("ROLE_" + role)) return true;
      }
      return false;
    }
  }
}
