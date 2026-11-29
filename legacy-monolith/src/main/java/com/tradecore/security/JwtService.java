package com.tradecore.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

@Service
public class JwtService {
  private final SecretKey key; private final Duration expiration;
  public JwtService(@Value("${security.jwt.secret}")String secret,@Value("${security.jwt.expiration-minutes:60}")long minutes){if(secret.getBytes(StandardCharsets.UTF_8).length<32)throw new IllegalArgumentException("JWT secret must be at least 32 bytes");key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));expiration=Duration.ofMinutes(minutes);}
  public String issue(String username,Collection<String> roles){Instant now=Instant.now();return Jwts.builder().subject(username).claim("roles",roles).issuedAt(Date.from(now)).expiration(Date.from(now.plus(expiration))).signWith(key).compact();}
  public Claims parse(String token){return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();}
  public long expirationSeconds(){return expiration.toSeconds();}
}
