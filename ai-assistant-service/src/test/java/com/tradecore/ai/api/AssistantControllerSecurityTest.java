package com.tradecore.ai.api;

import com.tradecore.ai.api.AssistantContracts.ChatResponse;
import com.tradecore.ai.config.AssistantProperties;
import com.tradecore.ai.config.SecurityConfig;
import com.tradecore.ai.service.AssistantService;
import com.tradecore.common.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AssistantController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@EnableConfigurationProperties(AssistantProperties.class)
@TestPropertySource(properties = "security.jwt.secret=test-secret-must-be-at-least-32-bytes-long")
class AssistantControllerSecurityTest {
  @Autowired private MockMvc mvc;
  @Autowired private JwtTokenService jwt;
  @MockitoBean private AssistantService service;

  @Test
  void requiresJwtAuthentication() throws Exception {
    mvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"Explain my portfolio\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void acceptsAuthenticatedValidRequest() throws Exception {
    when(service.chat(eq("Explain my portfolio"), any())).thenReturn(
        new ChatResponse("Your portfolio is grounded in live data.", List.of(), "request-1", Instant.now()));

    mvc.perform(post("/api/ai/chat").header("Authorization", "Bearer " + token())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"Explain my portfolio\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.answer").value("Your portfolio is grounded in live data."));
  }

  @Test
  void rejectsInvalidRequestBody() throws Exception {
    mvc.perform(post("/api/ai/chat").header("Authorization", "Bearer " + token())
            .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_AI_REQUEST"));
  }

  private String token() {
    return jwt.issue("buyer", List.of("USER", "TRADER"));
  }
}
