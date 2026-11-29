package com.tradecore.ai.rag;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tradecore.ai.api.AssistantContracts.DocumentationReference;
import com.tradecore.ai.config.AssistantProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "tradecore.ai.rag.enabled", havingValue = "true")
public class OllamaDocumentationRetriever implements DocumentationRetriever {
  private static final Logger log = LoggerFactory.getLogger(OllamaDocumentationRetriever.class);
  private static final int CHUNK_SIZE = 1200;
  private final RestClient ollama;
  private final AssistantProperties properties;
  private volatile List<EmbeddedChunk> index;

  public OllamaDocumentationRetriever(@Value("${spring.ai.ollama.base-url}") String baseUrl,
                                      AssistantProperties properties) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(2));
    requestFactory.setReadTimeout(Duration.ofSeconds(30));
    this.ollama = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    this.properties = properties;
  }

  @Override
  public List<DocumentationReference> retrieve(String question) {
    try {
      List<EmbeddedChunk> current = index();
      if (current.isEmpty()) return List.of();
      List<Double> questionVector = embeddings(List.of(question)).getFirst();
      Set<String> sources = new HashSet<>();
      return current.stream()
          .map(chunk -> new ScoredChunk(chunk, cosine(questionVector, chunk.vector())))
          .filter(scored -> scored.score() >= properties.getRag().getMinimumScore())
          .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
          .filter(scored -> sources.add(scored.chunk().source()))
          .limit(properties.getRag().getMaxDocuments())
          .map(scored -> new DocumentationReference(scored.chunk().source(),
              excerpt(scored.chunk().text()), scored.score()))
          .toList();
    } catch (Exception exception) {
      log.warn("RAG retrieval unavailable type={}", exception.getClass().getSimpleName());
      return List.of();
    }
  }

  private List<EmbeddedChunk> index() throws Exception {
    if (index != null) return index;
    synchronized (this) {
      if (index != null) return index;
      List<TextChunk> chunks = loadChunks();
      if (chunks.isEmpty()) return index = List.of();
      List<List<Double>> vectors = embeddings(chunks.stream().map(TextChunk::text).toList());
      List<EmbeddedChunk> built = new ArrayList<>();
      for (int i = 0; i < chunks.size() && i < vectors.size(); i++) {
        built.add(new EmbeddedChunk(chunks.get(i).source(), chunks.get(i).text(), vectors.get(i)));
      }
      index = List.copyOf(built);
      log.info("RAG index initialized chunks={} model={}", index.size(),
          properties.getRag().getEmbeddingModel());
      return index;
    }
  }

  private List<TextChunk> loadChunks() throws Exception {
    Resource[] resources = new PathMatchingResourcePatternResolver()
        .getResources("classpath*:knowledge/**/*.md");
    List<TextChunk> chunks = new ArrayList<>();
    for (Resource resource : resources) {
      String source = sourceName(resource.getFilename());
      String text = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      for (int start = 0; start < text.length(); start += CHUNK_SIZE) {
        int end = Math.min(text.length(), start + CHUNK_SIZE);
        chunks.add(new TextChunk(source, text.substring(start, end)));
      }
    }
    return chunks;
  }

  private List<List<Double>> embeddings(List<String> input) {
    EmbeddingResponse response = ollama.post().uri("/api/embed")
        .body(new EmbeddingRequest(properties.getRag().getEmbeddingModel(), input, 0))
        .retrieve().body(EmbeddingResponse.class);
    if (response == null || response.embeddings() == null || response.embeddings().isEmpty()) {
      throw new IllegalStateException("Ollama returned no embeddings");
    }
    return response.embeddings();
  }

  private static double cosine(List<Double> left, List<Double> right) {
    if (left.size() != right.size() || left.isEmpty()) return 0;
    double dot = 0;
    double leftNorm = 0;
    double rightNorm = 0;
    for (int i = 0; i < left.size(); i++) {
      dot += left.get(i) * right.get(i);
      leftNorm += left.get(i) * left.get(i);
      rightNorm += right.get(i) * right.get(i);
    }
    return leftNorm == 0 || rightNorm == 0 ? 0 : dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
  }

  private static String sourceName(String filename) {
    if ("README.md".equals(filename)) return "README.md";
    return "docs/" + filename;
  }

  private static String excerpt(String text) {
    String compact = text.replaceAll("\\s+", " ").trim();
    return compact.length() <= 420 ? compact : compact.substring(0, 417) + "...";
  }

  private record TextChunk(String source, String text) {}
  private record EmbeddedChunk(String source, String text, List<Double> vector) {}
  private record ScoredChunk(EmbeddedChunk chunk, double score) {}
  private record EmbeddingRequest(String model, List<String> input,
                                  @JsonProperty("keep_alive") int keepAlive) {}
  private record EmbeddingResponse(List<List<Double>> embeddings) {}
}
