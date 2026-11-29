package com.tradecore.ai.api;

public final class AssistantExceptions {
  private AssistantExceptions() {}

  public static class UnsafePromptException extends RuntimeException {
    public UnsafePromptException(String message) { super(message); }
  }

  public static class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException() { super("AI assistant request limit exceeded"); }
  }

  public static class AssistantUnavailableException extends RuntimeException {
    public AssistantUnavailableException(String message) { super(message); }
    public AssistantUnavailableException(String message, Throwable cause) { super(message, cause); }
  }

  public static class UnauthorizedDataAccessException extends RuntimeException {
    public UnauthorizedDataAccessException() { super("The requested data is not authorized"); }
  }

  public static class InvalidToolInputException extends RuntimeException {
    public InvalidToolInputException(String message) { super(message); }
  }
}
