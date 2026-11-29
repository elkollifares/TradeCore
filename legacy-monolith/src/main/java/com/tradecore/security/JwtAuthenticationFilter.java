package com.tradecore.security;

import jakarta.servlet.*; import jakarta.servlet.http.*;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
  private final JwtService jwt; private final DatabaseUserDetailsService users;
  public JwtAuthenticationFilter(JwtService jwt,DatabaseUserDetailsService users){this.jwt=jwt;this.users=users;}
  protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException {String header=request.getHeader(HttpHeaders.AUTHORIZATION);if(header!=null&&header.startsWith("Bearer ")&&SecurityContextHolder.getContext().getAuthentication()==null){try{String username=jwt.parse(header.substring(7)).getSubject();UserDetails details=users.loadUserByUsername(username);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(details,null,details.getAuthorities()));}catch(Exception ignored){SecurityContextHolder.clearContext();}}chain.doFilter(request,response);}
}
