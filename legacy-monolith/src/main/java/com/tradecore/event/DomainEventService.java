package com.tradecore.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradecore.domain.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class DomainEventService {
  public record OrderAccepted(UUID orderId,UUID instrumentId) {}
  private final OutboxEventRepository outbox; private final ObjectMapper mapper; private final ApplicationEventPublisher publisher;
  public DomainEventService(OutboxEventRepository outbox,ObjectMapper mapper,ApplicationEventPublisher publisher){this.outbox=outbox;this.mapper=mapper;this.publisher=publisher;}
  public void record(String type,String aggregateType,UUID id,Object body){try{outbox.save(new OutboxEvent(type,aggregateType,id,mapper.writeValueAsString(body)));}catch(JsonProcessingException e){throw new IllegalStateException("Cannot serialize event",e);}}
  public void accepted(TradingOrder order){record("OrderAccepted","Order",order.getId(),Map.of("orderId",order.getId(),"instrumentId",order.getInstrumentId()));publisher.publishEvent(new OrderAccepted(order.getId(),order.getInstrumentId()));}
}
