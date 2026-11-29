package com.tradecore.fix;

import quickfix.*; import quickfix.field.*; import quickfix.fix44.NewOrderSingle; import java.io.FileInputStream; import java.time.LocalDateTime;

public final class FixSimulatorClient implements Application {
  public static void main(String[] args)throws Exception{String config=args.length==0?"fix/client.cfg":args[0];SessionSettings settings=new SessionSettings(new FileInputStream(config));FixSimulatorClient app=new FixSimulatorClient();SocketInitiator initiator=new SocketInitiator(app,new FileStoreFactory(settings),settings,new ScreenLogFactory(settings),new DefaultMessageFactory());initiator.start();Thread.sleep(5000);initiator.stop();}
  public void onCreate(SessionID id){} public void onLogout(SessionID id){} public void toAdmin(Message m,SessionID id){} public void fromAdmin(Message m,SessionID id){} public void toApp(Message m,SessionID id){} public void fromApp(Message m,SessionID id){System.out.println("FIX response: "+m);}
  public void onLogon(SessionID id){NewOrderSingle order=new NewOrderSingle();order.set(new ClOrdID("fix-"+System.currentTimeMillis()));order.set(new Side(System.getProperty("fix.side","1").charAt(0)));order.set(new TransactTime(LocalDateTime.now()));order.set(new OrdType(OrdType.LIMIT));order.set(new Symbol(System.getProperty("fix.symbol","ACME")));order.set(new OrderQty(Double.parseDouble(System.getProperty("fix.quantity","10"))));order.set(new Price(Double.parseDouble(System.getProperty("fix.price","100"))));order.set(new Account(System.getProperty("fix.account")));try{Session.sendToTarget(order,id);}catch(SessionNotFound e){throw new IllegalStateException(e);}}
}
