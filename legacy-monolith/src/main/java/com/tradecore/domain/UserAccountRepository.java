package com.tradecore.domain;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface UserAccountRepository extends JpaRepository<UserAccount,UUID>{Optional<UserAccount> findByUsername(String username);}
