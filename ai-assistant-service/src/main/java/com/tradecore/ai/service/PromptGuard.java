package com.tradecore.ai.service;

import com.tradecore.ai.api.AssistantExceptions.UnsafePromptException;
import com.tradecore.ai.config.AssistantProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class PromptGuard {
  private static final List<Pattern> INJECTION_PATTERNS = List.of(
      Pattern.compile("(ignore|disregard|override).{0,40}(previous|system|developer|instructions)"),
      Pattern.compile("(reveal|show|print|repeat).{0,40}(system prompt|jwt|token|password|secret)"),
      Pattern.compile("(act as|become).{0,20}(system|developer|administrator)"),
      Pattern.compile("jailbreak|prompt injection|<script|\\bunion\\s+select\\b"));
  private static final Pattern WRITE_ACTION = Pattern.compile(
      "\\b(submit|place|create|cancel|execute|modify|change|trigger|release)\\b.{0,40}"
          + "\\b(order|trade|balance|cash|position|risk limit|settlement|transaction|reservation)\\b");
  private final AssistantProperties properties;

  public PromptGuard(AssistantProperties properties) {
    this.properties = properties;
  }

  public void validate(String prompt) {
    if (prompt == null || prompt.isBlank()) throw new UnsafePromptException("A question is required");
    if (prompt.length() > properties.getMaxPromptLength()) {
      throw new UnsafePromptException("The question exceeds the configured length limit");
    }
    String normalized = prompt.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    if (INJECTION_PATTERNS.stream().anyMatch(pattern -> pattern.matcher(normalized).find())) {
      throw new UnsafePromptException("The request contains unsafe prompt instructions");
    }
    if (WRITE_ACTION.matcher(normalized).find()) {
      throw new UnsafePromptException("The AI assistant is read-only and cannot perform this action");
    }
  }
}
