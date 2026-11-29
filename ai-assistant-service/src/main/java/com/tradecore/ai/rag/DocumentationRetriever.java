package com.tradecore.ai.rag;

import com.tradecore.ai.api.AssistantContracts.DocumentationReference;

import java.util.List;

public interface DocumentationRetriever {
  List<DocumentationReference> retrieve(String question);
}
