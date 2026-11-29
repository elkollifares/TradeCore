package com.tradecore.risk;

import com.tradecore.api.Exceptions; import com.tradecore.domain.*; import org.junit.jupiter.api.*; import org.mockito.*; import java.math.BigDecimal; import java.util.*; import static org.assertj.core.api.Assertions.*; import static org.mockito.Mockito.*;

class RiskServiceTest {
  RiskLimitRepository repository=mock(RiskLimitRepository.class); RiskService service=new RiskService(repository); UUID accountId=UUID.randomUUID();
  @Test void rejectsQuantityAboveLimit(){Account account=new Account("A",UUID.randomUUID(),new BigDecimal("10000"));setId(account,accountId);when(repository.findByAccountId(accountId)).thenReturn(Optional.of(new RiskLimit(accountId,5,new BigDecimal("10000"),new BigDecimal("10000"))));TradingOrder order=new TradingOrder(accountId,UUID.randomUUID(),Types.Side.BUY,Types.OrderType.LIMIT,6,BigDecimal.TEN,"k");assertThatThrownBy(()->service.validate(account,null,order,BigDecimal.TEN)).isInstanceOf(Exceptions.RiskRejected.class).hasMessage("MAX_ORDER_QUANTITY");}
  private static void setId(BaseEntity entity,UUID id){try{var field=BaseEntity.class.getDeclaredField("id");field.setAccessible(true);field.set(entity,id);}catch(Exception e){throw new RuntimeException(e);}}
}
