package com.tradecore.fix;

import com.tradecore.api.ApiModels; import com.tradecore.domain.*; import com.tradecore.order.OrderService;
import org.springframework.stereotype.Component; import quickfix.*; import quickfix.MessageCracker.Handler; import quickfix.field.*; import quickfix.fix44.ExecutionReport; import quickfix.fix44.NewOrderSingle; import quickfix.fix44.OrderCancelReject; import quickfix.fix44.OrderCancelRequest; import java.math.BigDecimal; import java.util.UUID;

@Component
public class FixGateway extends MessageCracker implements Application {
  private final OrderService orders; private final InstrumentRepository instruments;
  public FixGateway(OrderService orders,InstrumentRepository instruments){this.orders=orders;this.instruments=instruments;}
  public void onCreate(SessionID id){} public void onLogon(SessionID id){} public void onLogout(SessionID id){}
  public void toAdmin(Message message,SessionID id){} public void fromAdmin(Message message,SessionID id) throws FieldNotFound,IncorrectDataFormat,IncorrectTagValue,RejectLogon{}
  public void toApp(Message message,SessionID id) throws DoNotSend{}
  public void fromApp(Message message,SessionID id) throws FieldNotFound,IncorrectDataFormat,IncorrectTagValue,UnsupportedMessageType{crack(message,id);}
  @Handler public void onMessage(NewOrderSingle message,SessionID sessionId)throws FieldNotFound {
    String clientId=message.getClOrdID().getValue();
    try{
      UUID account=UUID.fromString(message.getAccount().getValue());Instrument instrument=instruments.findBySymbol(message.getSymbol().getValue()).orElseThrow();
      Types.Side side=message.getSide().getValue()==Side.BUY?Types.Side.BUY:Types.Side.SELL;Types.OrderType type=message.getOrdType().getValue()==OrdType.LIMIT?Types.OrderType.LIMIT:Types.OrderType.MARKET;
      BigDecimal price=message.isSetField(Price.FIELD)?BigDecimal.valueOf(message.getPrice().getValue()):null;
      TradingOrder order=orders.submit(new ApiModels.OrderRequest(account,instrument.getId(),side,type,(long)message.getOrderQty().getValue(),price,clientId));
      sendExecution(message,order,sessionId);
    }catch(Exception e){sendReject(message,clientId,e.getMessage(),sessionId);}
  }
  @Handler public void onMessage(OrderCancelRequest message,SessionID sessionId)throws FieldNotFound {
    try{UUID orderId=UUID.fromString(message.getOrderID().getValue());TradingOrder order=orders.cancel(orderId);ExecutionReport report=baseReport(message.getClOrdID().getValue(),order);report.set(new ExecType(ExecType.CANCELED));report.set(new OrdStatus(OrdStatus.CANCELED));Session.sendToTarget(report,sessionId);}catch(Exception e){OrderCancelReject reject=new OrderCancelReject();reject.set(new OrderID(message.isSetField(OrderID.FIELD)?message.getOrderID().getValue():"UNKNOWN"));reject.set(message.getClOrdID());reject.set(new OrigClOrdID(message.getOrigClOrdID().getValue()));reject.set(new OrdStatus(OrdStatus.REJECTED));reject.set(new CxlRejResponseTo(CxlRejResponseTo.ORDER_CANCEL_REQUEST));reject.set(new Text(safe(e.getMessage())));send(reject,sessionId);}
  }
  private void sendExecution(NewOrderSingle source,TradingOrder order,SessionID id)throws FieldNotFound{ExecutionReport report=baseReport(source.getClOrdID().getValue(),order);boolean rejected=order.getStatus()==Types.OrderStatus.REJECTED;report.set(new ExecType(rejected?ExecType.REJECTED:ExecType.NEW));report.set(new OrdStatus(rejected?OrdStatus.REJECTED:OrdStatus.NEW));report.set(source.getSide());report.set(source.getSymbol());if(rejected)report.set(new Text(safe(order.getRejectionReason())));send(report,id);}
  private static ExecutionReport baseReport(String clientId,TradingOrder order){ExecutionReport report=new ExecutionReport();report.set(new OrderID(order.getId().toString()));report.set(new ExecID(UUID.randomUUID().toString()));report.set(new ClOrdID(clientId));report.set(new LeavesQty(order.remaining()));report.set(new CumQty(order.getFilledQuantity()));report.set(new AvgPx(0));return report;}
  private void sendReject(NewOrderSingle source,String clientId,String reason,SessionID id){ExecutionReport report=new ExecutionReport();report.set(new OrderID("NONE"));report.set(new ExecID(UUID.randomUUID().toString()));report.set(new ClOrdID(clientId));report.set(new ExecType(ExecType.REJECTED));report.set(new OrdStatus(OrdStatus.REJECTED));report.set(new LeavesQty(0));report.set(new CumQty(0));report.set(new AvgPx(0));report.set(new Text(safe(reason)));try{report.set(source.getSide());report.set(source.getSymbol());}catch(FieldNotFound ignored){}send(report,id);}
  private static String safe(String text){return text==null?"Rejected":text.substring(0,Math.min(200,text.length()));}
  private static void send(Message message,SessionID id){try{Session.sendToTarget(message,id);}catch(SessionNotFound ignored){}}
}
