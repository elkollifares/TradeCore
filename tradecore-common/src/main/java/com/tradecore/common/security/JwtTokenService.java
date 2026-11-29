package com.tradecore.common.security;

import io.jsonwebtoken.*; import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey; import java.nio.charset.StandardCharsets; import java.time.*; import java.util.*;

public final class JwtTokenService {
  private final SecretKey key; private final Duration expiration;
  public JwtTokenService(String secret,Duration expiration){if(secret==null||secret.getBytes(StandardCharsets.UTF_8).length<32)throw new IllegalArgumentException("JWT secret must contain at least 32 bytes");this.key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));this.expiration=expiration;}
  public String issue(String subject,Collection<String> roles){Instant now=Instant.now();return Jwts.builder().subject(subject).claim("roles",roles).issuedAt(Date.from(now)).expiration(Date.from(now.plus(expiration))).signWith(key).compact();}
  public Claims parse(String token){return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();}
  public Duration expiration(){return expiration;}
}
