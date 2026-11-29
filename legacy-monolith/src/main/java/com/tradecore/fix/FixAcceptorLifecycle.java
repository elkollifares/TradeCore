package com.tradecore.fix;

import org.springframework.beans.factory.annotation.Value; import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty; import org.springframework.context.SmartLifecycle; import org.springframework.stereotype.Component; import quickfix.*; import java.io.InputStream;

@Component @ConditionalOnProperty(name="tradecore.fix.enabled",havingValue="true")
public class FixAcceptorLifecycle implements SmartLifecycle {
  private final FixGateway gateway; private final String config; private SocketAcceptor acceptor; private volatile boolean running;
  public FixAcceptorLifecycle(FixGateway gateway,@Value("${tradecore.fix.acceptor-config:fix/acceptor.cfg}")String config){this.gateway=gateway;this.config=config;}
  public void start(){try(InputStream input=Thread.currentThread().getContextClassLoader().getResourceAsStream(config)){SessionSettings settings=input==null?new SessionSettings(config):new SessionSettings(input);acceptor=new SocketAcceptor(gateway,new FileStoreFactory(settings),settings,new ScreenLogFactory(settings),new DefaultMessageFactory());acceptor.start();running=true;}catch(Exception e){throw new IllegalStateException("Cannot start FIX acceptor",e);}}
  public void stop(){if(acceptor!=null)acceptor.stop();running=false;} public boolean isRunning(){return running;} public boolean isAutoStartup(){return true;} public int getPhase(){return Integer.MAX_VALUE-100;}
}
