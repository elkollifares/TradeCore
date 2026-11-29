package com.tradecore.ai.rag;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class RagConfiguration {
  @Bean
  @ConditionalOnMissingBean(DocumentationRetriever.class)
  DocumentationRetriever disabledDocumentationRetriever() {
    return question -> List.of();
  }
}
