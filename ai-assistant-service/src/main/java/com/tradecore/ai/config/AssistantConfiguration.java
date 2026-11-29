package com.tradecore.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class AssistantConfiguration {
  @Bean(destroyMethod = "close")
  ExecutorService assistantExecutor() {
    return Executors.newVirtualThreadPerTaskExecutor();
  }
}
