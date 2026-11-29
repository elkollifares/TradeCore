package com.tradecore.ai;

import com.tradecore.ai.config.AssistantProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AssistantProperties.class)
public class AiAssistantApplication {
  public static void main(String[] args) {
    SpringApplication.run(AiAssistantApplication.class, args);
  }
}
