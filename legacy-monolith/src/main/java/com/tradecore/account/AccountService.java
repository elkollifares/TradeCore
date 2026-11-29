package com.tradecore.account;

import com.tradecore.api.*; import com.tradecore.domain.*; import com.tradecore.security.DatabaseUserDetailsService;
import org.springframework.stereotype.Service; import org.springframework.transaction.annotation.Transactional; import java.math.BigDecimal; import java.util.*;

@Service
public class AccountService {
  private final AccountRepository accounts; private final UserAccountRepository users; private final AuditRecordRepository audits;
  public AccountService(AccountRepository accounts,UserAccountRepository users,AuditRecordRepository audits){this.accounts=accounts;this.users=users;this.audits=audits;}
  @Transactional public Account create(String username,ApiModels.CreateAccountRequest request){UserAccount owner=users.findByUsername(username).orElseThrow(()->new Exceptions.NotFound("User not found"));Account account=accounts.save(new Account(request.accountNumber(),owner.getId(),request.initialCash()));audits.save(new AuditRecord(Types.AuditType.ACCOUNT_CREATED,"Account",account.getId(),null));return account;}
  @Transactional(readOnly=true) public Account get(UUID id){return accounts.findById(id).orElseThrow(()->new Exceptions.NotFound("Account not found"));}
  @Transactional(readOnly=true) public List<Account> mine(String username){UserAccount user=users.findByUsername(username).orElseThrow();return accounts.findByOwnerId(user.getId());}
}
