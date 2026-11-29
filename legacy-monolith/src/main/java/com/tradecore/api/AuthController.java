package com.tradecore.api;

import com.tradecore.security.JwtService; import jakarta.validation.Valid; import org.springframework.security.authentication.*; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/auth")
public class AuthController {
  private final AuthenticationManager manager; private final JwtService jwt;
  public AuthController(AuthenticationManager manager,JwtService jwt){this.manager=manager;this.jwt=jwt;}
  @PostMapping("/login") public ApiModels.TokenResponse login(@Valid @RequestBody ApiModels.LoginRequest request){Authentication auth=manager.authenticate(new UsernamePasswordAuthenticationToken(request.username(),request.password()));String token=jwt.issue(auth.getName(),auth.getAuthorities().stream().map(Object::toString).toList());return new ApiModels.TokenResponse(token,"Bearer",jwt.expirationSeconds());}
}
