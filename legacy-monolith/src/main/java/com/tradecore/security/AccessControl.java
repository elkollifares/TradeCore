package com.tradecore.security;

import com.tradecore.api.Exceptions;
import com.tradecore.domain.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class AccessControl {
  private final AccountRepository accounts; private final DatabaseUserDetailsService users;
  public AccessControl(AccountRepository accounts,DatabaseUserDetailsService users){this.accounts=accounts;this.users=users;}
  public void account(UUID accountId,Authentication auth){if(auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")||a.getAuthority().equals("ROLE_RISK_MANAGER")))return;Account account=accounts.findById(accountId).orElseThrow(()->new Exceptions.NotFound("Account not found"));UserAccount user=users.domainUser(auth.getName());if(!account.getOwnerId().equals(user.getId()))throw new Exceptions.Forbidden("Account access denied");}
}
