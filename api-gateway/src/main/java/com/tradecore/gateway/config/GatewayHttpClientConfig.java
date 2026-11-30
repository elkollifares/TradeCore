package com.tradecore.gateway.config;

import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class GatewayHttpClientConfig {
  static final Duration DNS_CACHE_TTL = Duration.ofSeconds(1);

  @Bean
  HttpClientCustomizer dockerDnsRefreshCustomizer() {
    return httpClient -> httpClient.resolver(resolver -> resolver
        .cacheMinTimeToLive(Duration.ZERO)
        .cacheMaxTimeToLive(DNS_CACHE_TTL)
        .cacheNegativeTimeToLive(Duration.ZERO));
  }
}
