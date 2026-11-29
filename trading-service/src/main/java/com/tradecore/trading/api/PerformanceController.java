package com.tradecore.trading.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;

@RestController
public class PerformanceController {
  private final ObjectMapper json;

  public PerformanceController(ObjectMapper json) {
    this.json = json;
  }

  @GetMapping("/api/performance")
  public ResponseEntity<Map<String, Object>> performance() throws IOException {
    var artifact = new ClassPathResource("performance-results.json");
    if (!artifact.exists()) {
      return ResponseEntity.noContent().build();
    }
    return ResponseEntity.ok(json.readValue(artifact.getInputStream(), new TypeReference<>() {}));
  }
}
