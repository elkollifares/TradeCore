package com.tradecore.ai.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "OLLAMA_INTEGRATION_TEST", matches = "(?i)true")
class OllamaSmokeIntegrationTest {
  @Test
  void configuredLocalModelAnswersWithoutExternalApiCredentials() {
    String baseUrl = System.getenv().getOrDefault("OLLAMA_BASE_URL", "http://localhost:11434");
    String model = System.getenv().getOrDefault("OLLAMA_MODEL", "qwen3:4b");

    JsonNode response = RestClient.create(baseUrl).post().uri("/api/chat")
        .body(Map.of(
            "model", model,
            "stream", false,
            "messages", new Object[] {Map.of("role", "user", "content", "Reply with the word ready.")}
        ))
        .retrieve().body(JsonNode.class);

    assertThat(response).isNotNull();
    assertThat(response.path("message").path("content").asText()).isNotBlank();
  }
}
