package com.tradecore.security;
import org.junit.jupiter.api.Test; import java.util.List; import static org.assertj.core.api.Assertions.*;
class JwtServiceTest {@Test void issuesAndValidatesToken(){JwtService service=new JwtService("01234567890123456789012345678901",5);String token=service.issue("alice",List.of("ROLE_TRADER"));assertThat(service.parse(token).getSubject()).isEqualTo("alice");}}
