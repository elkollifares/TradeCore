package com.tradecore.ai.service;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class SensitiveDataRedactor {
  private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}");

  public String redact(String text) {
    if (text == null) return "Requested information is unavailable.";
    return JWT.matcher(text).replaceAll("[REDACTED_TOKEN]");
  }
}
