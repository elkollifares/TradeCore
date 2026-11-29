package com.tradecore.security;

import com.tradecore.domain.*;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
  private final UserAccountRepository users;
  public DatabaseUserDetailsService(UserAccountRepository users){this.users=users;}
  public UserDetails loadUserByUsername(String username){UserAccount user=users.findByUsername(username).orElseThrow(()->new UsernameNotFoundException("Invalid credentials"));return User.withUsername(user.getUsername()).password(user.getPasswordHash()).roles(user.getRoles().stream().map(Enum::name).toArray(String[]::new)).build();}
  public UserAccount domainUser(String username){return users.findByUsername(username).orElseThrow(()->new UsernameNotFoundException("User not found"));}
}
