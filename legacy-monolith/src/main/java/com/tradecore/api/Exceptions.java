package com.tradecore.api;

public final class Exceptions {
  private Exceptions() {}
  public static class NotFound extends RuntimeException { public NotFound(String message){super(message);} }
  public static class Forbidden extends RuntimeException { public Forbidden(String message){super(message);} }
  public static class Conflict extends RuntimeException { public Conflict(String message){super(message);} }
  public static class RiskRejected extends RuntimeException { public RiskRejected(String message){super(message);} }
  public static class Overloaded extends RuntimeException { public Overloaded(String message){super(message);} }
}
