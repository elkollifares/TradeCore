package com.tradecore.domain;

import jakarta.persistence.*;
import java.util.*;

@Entity @Table(name="app_users")
public class UserAccount extends BaseEntity {
  @Column(nullable=false, unique=true) private String username;
  @Column(nullable=false) private String passwordHash;
  @ElementCollection(fetch=FetchType.EAGER) @CollectionTable(name="user_roles", joinColumns=@JoinColumn(name="user_id"))
  @Enumerated(EnumType.STRING) @Column(name="role") private Set<Types.Role> roles = new HashSet<>();
  protected UserAccount() {}
  public UserAccount(String username, String passwordHash, Set<Types.Role> roles) { this.username=username; this.passwordHash=passwordHash; this.roles=roles; }
  public String getUsername() { return username; } public String getPasswordHash() { return passwordHash; } public Set<Types.Role> getRoles() { return roles; }
}
