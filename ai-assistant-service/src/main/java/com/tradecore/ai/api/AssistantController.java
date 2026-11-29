package com.tradecore.ai.api;

import com.tradecore.ai.api.AssistantContracts.AssistantStatus;
import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantContracts.ChatRequest;
import com.tradecore.ai.api.AssistantContracts.ChatResponse;
import com.tradecore.ai.config.AssistantProperties;
import com.tradecore.ai.service.AssistantService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ai")
public class AssistantController {
  private final AssistantService service;
  private final AssistantProperties properties;

  public AssistantController(AssistantService service, AssistantProperties properties) {
    this.service = service;
    this.properties = properties;
  }

  @PostMapping("/chat")
  public ChatResponse chat(@Valid @RequestBody ChatRequest request, Authentication authentication,
                           @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
    Set<String> roles = authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
        .collect(Collectors.toUnmodifiableSet());
    return service.chat(request.message(),
        new CallerContext(authentication.getName(), authorization, roles));
  }

  @GetMapping("/status")
  public AssistantStatus status() {
    return new AssistantStatus(properties.getModel(), properties.getRag().isEnabled(), true);
  }
}
