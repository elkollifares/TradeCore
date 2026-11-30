package com.tradecore.ai.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties("tradecore.ai")
public class AssistantProperties {
  @NotBlank private String model = "qwen3:4b";
  @NotNull private Duration timeout = Duration.ofSeconds(75);
  @NotNull private Duration groundedTimeout = Duration.ofSeconds(20);
  @Min(1) @Max(120) private int requestsPerMinute = 12;
  @Min(100) @Max(10000) private int maxPromptLength = 2000;
  @Valid private Rag rag = new Rag();

  public String getModel() { return model; }
  public void setModel(String model) { this.model = model; }
  public Duration getTimeout() { return timeout; }
  public void setTimeout(Duration timeout) { this.timeout = timeout; }
  public Duration getGroundedTimeout() { return groundedTimeout; }
  public void setGroundedTimeout(Duration groundedTimeout) { this.groundedTimeout = groundedTimeout; }
  public int getRequestsPerMinute() { return requestsPerMinute; }
  public void setRequestsPerMinute(int requestsPerMinute) { this.requestsPerMinute = requestsPerMinute; }
  public int getMaxPromptLength() { return maxPromptLength; }
  public void setMaxPromptLength(int maxPromptLength) { this.maxPromptLength = maxPromptLength; }
  public Rag getRag() { return rag; }
  public void setRag(Rag rag) { this.rag = rag; }

  public static class Rag {
    private boolean enabled;
    @NotBlank private String embeddingModel = "nomic-embed-text";
    @Min(1) @Max(8) private int maxDocuments = 3;
    @Min(0) @Max(1) private double minimumScore = 0.35;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getEmbeddingModel() { return embeddingModel; }
    public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
    public int getMaxDocuments() { return maxDocuments; }
    public void setMaxDocuments(int maxDocuments) { this.maxDocuments = maxDocuments; }
    public double getMinimumScore() { return minimumScore; }
    public void setMinimumScore(double minimumScore) { this.minimumScore = minimumScore; }
  }
}
