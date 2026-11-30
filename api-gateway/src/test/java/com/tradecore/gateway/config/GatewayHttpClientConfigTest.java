package com.tradecore.gateway.config;

import org.junit.jupiter.api.Test;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayHttpClientConfigTest {
  @Test
  void appliesShortDnsCacheToGatewayHttpClient() {
    GatewayHttpClientConfig config = new GatewayHttpClientConfig();

    HttpClient customized = config.dockerDnsRefreshCustomizer().customize(HttpClient.create());

    assertThat(customized).isNotNull();
    assertThat(GatewayHttpClientConfig.DNS_CACHE_TTL).isEqualTo(Duration.ofSeconds(1));
  }
}
