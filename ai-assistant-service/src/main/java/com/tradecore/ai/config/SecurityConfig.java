package com.tradecore.ai.config;

import com.tradecore.common.security.JwtTokenService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

@Configuration
public class SecurityConfig {
  @Bean
  JwtTokenService jwtTokenService(@Value("${security.jwt.secret}") String secret) {
    return new JwtTokenService(secret, Duration.ofHours(1));
  }

  @Bean
  JwtFilter jwtFilter(JwtTokenService jwtTokenService) {
    return new JwtFilter(jwtTokenService);
  }

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, JwtFilter filter) throws Exception {
    return http.csrf(csrf -> csrf.disable())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(
            (request, response, failure) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**").permitAll()
            .requestMatchers("/api/ai/**").authenticated()
            .anyRequest().denyAll())
        .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
        .build();
  }

  static final class JwtFilter extends OncePerRequestFilter {
    private final JwtTokenService jwtTokenService;

    JwtFilter(JwtTokenService jwtTokenService) {
      this.jwtTokenService = jwtTokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
      try {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
          Claims claims = jwtTokenService.parse(header.substring(7));
          List<?> roles = claims.get("roles", List.class);
          var authorities = roles == null ? List.<SimpleGrantedAuthority>of() : roles.stream()
              .map(Object::toString)
              .map(role -> new SimpleGrantedAuthority(role.startsWith("ROLE_") ? role : "ROLE_" + role))
              .toList();
          SecurityContextHolder.getContext().setAuthentication(
              new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities));
        }
      } catch (Exception ignored) {
        SecurityContextHolder.clearContext();
      }
      chain.doFilter(request, response);
    }
  }
}
