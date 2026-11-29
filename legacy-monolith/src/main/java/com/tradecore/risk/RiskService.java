package com.tradecore.risk;

import com.tradecore.api.Exceptions;
import com.tradecore.domain.*;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;

@Service
public class RiskService {
  private final RiskLimitRepository limits;
  public RiskService(RiskLimitRepository limits){this.limits=limits;}
  public void validate(Account account, Position position, TradingOrder order, BigDecimal valuationPrice){
    RiskLimit limit=limits.findByAccountId(account.getId()).orElseThrow(()->new Exceptions.RiskRejected("No risk limit configured"));
    if(order.getQuantity()>limit.getMaxOrderQuantity())reject("MAX_ORDER_QUANTITY");
    BigDecimal value=Money.multiply(valuationPrice,order.getQuantity());
    if(value.compareTo(limit.getMaxOrderValue())>0)reject("MAX_ORDER_VALUE");
    if(account.getReservedCash().add(value).compareTo(limit.getMaxAccountExposure())>0)reject("MAX_ACCOUNT_EXPOSURE");
    long projectedQuantity=position==null?order.getQuantity():Math.addExact(position.getQuantity(),order.getSide()==Types.Side.BUY?order.getQuantity():0);
    if(order.getSide()==Types.Side.BUY&&Money.multiply(valuationPrice,projectedQuantity).compareTo(limit.getMaxInstrumentExposure())>0)reject("MAX_INSTRUMENT_EXPOSURE");
    if(order.getSide()==Types.Side.BUY&&account.getAvailableCash().compareTo(value)<0)reject("INSUFFICIENT_CASH");
    if(order.getSide()==Types.Side.SELL&&(position==null||position.getQuantity()-position.getReservedQuantity()<order.getQuantity()))reject("INSUFFICIENT_POSITION");
  }
  private static void reject(String reason){throw new Exceptions.RiskRejected(reason);}
}
