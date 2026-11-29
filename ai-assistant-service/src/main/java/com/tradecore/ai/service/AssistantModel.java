package com.tradecore.ai.service;

import com.tradecore.ai.tool.TradeCoreTools;

public interface AssistantModel {
  String answer(String question, String documentationContext, TradeCoreTools tools);
}
