package com.tradecore.ai.service;

import com.tradecore.ai.api.AssistantExceptions.RateLimitExceededException;
import com.tradecore.ai.config.AssistantProperties;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class UserRateLimiter {
  private final Map<String, Deque<Instant>> requests = new ConcurrentHashMap<>();
  private final AssistantProperties properties;

  public UserRateLimiter(AssistantProperties properties) {
    this.properties = properties;
  }

  public void acquire(String username) {
    Instant cutoff = Instant.now().minusSeconds(60);
    Deque<Instant> window = requests.computeIfAbsent(username, ignored -> new ArrayDeque<>());
    synchronized (window) {
      while (!window.isEmpty() && window.peekFirst().isBefore(cutoff)) window.removeFirst();
      if (window.size() >= properties.getRequestsPerMinute()) {
        throw new RateLimitExceededException();
      }
      window.addLast(Instant.now());
    }
  }
}
