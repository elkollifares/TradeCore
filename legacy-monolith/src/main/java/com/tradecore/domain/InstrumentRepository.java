package com.tradecore.domain;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface InstrumentRepository extends JpaRepository<Instrument,UUID>{Optional<Instrument> findBySymbol(String symbol);}
