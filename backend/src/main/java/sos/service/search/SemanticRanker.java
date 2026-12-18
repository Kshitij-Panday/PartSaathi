package sos.service.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SemanticRanker {
  static final String MODEL = "sentence-transformers/all-MiniLM-L6-v2";
  record Candidate(String id, String text) {}
  record Ranking(String status, Map<String, Double> scores) {}

  private final HttpClient client = HttpClient.newBuilder()
      .connectTimeout(Duration.ofMillis(250)).proxy(HttpClient.Builder.NO_PROXY).build();
  private final Semaphore capacity = new Semaphore(4);
  private final ObjectMapper mapper;
  private final boolean enabled;
  private final String url;
  private final int timeout;

  public SemanticRanker(ObjectMapper mapper, @Value("${hybrid.enabled:false}") boolean enabled,
      @Value("${hybrid.url:}") String url, @Value("${hybrid.timeout-ms:1500}") int timeout) {
    this.mapper = mapper;
    this.enabled = enabled;
    this.url = url;
    this.timeout = Math.clamp(timeout, 50, 3000);
  }

  Ranking rank(String query, List<Candidate> candidates) {
    if (!enabled) return new Ranking("DISABLED", Map.of());
    if (candidates.isEmpty()) return new Ranking("NOT_NEEDED", Map.of());
    if (!capacity.tryAcquire()) return unavailable();
    try {
      URI uri = URI.create(url).resolve("/rank");
      if (!"http".equals(uri.getScheme()) || !"127.0.0.1".equals(uri.getHost())
          || uri.getUserInfo() != null || uri.getPort() < 1) return unavailable();
      var body = mapper.writeValueAsBytes(Map.of("query", query, "candidates", candidates));
      var request = HttpRequest.newBuilder(uri).timeout(Duration.ofMillis(timeout))
          .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
      var future = client.sendAsync(request, info -> {
        long bytes = info.headers().firstValueAsLong("Content-Length").orElse(-1);
        if (info.statusCode() != 200 || bytes < 1 || bytes > 8192)
          throw new IllegalArgumentException("Invalid rank response");
        return HttpResponse.BodySubscribers.ofByteArray();
      });
      byte[] data;
      try {
        data = future.get(timeout, TimeUnit.MILLISECONDS).body();
      } finally {
        future.cancel(true);
      }
      var json = mapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .readTree(data);
      var rows = json.path("results");
      if (!MODEL.equals(json.path("model").asText()) || !rows.isArray()
          || rows.size() != candidates.size()) return unavailable();
      Map<String, Double> scores = new HashMap<>();
      for (var row : rows) {
        var value = row.path("similarity");
        if (!row.path("id").isTextual() || !value.isNumber()
            || !Double.isFinite(value.asDouble()) || Math.abs(value.asDouble()) > 1
            || scores.put(row.path("id").textValue(), value.asDouble()) != null) return unavailable();
      }
      if (!candidates.stream().allMatch(c -> scores.containsKey(c.id()))) return unavailable();
      return new Ranking("RANKED", scores);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return unavailable();
    } catch (java.io.IOException | java.util.concurrent.ExecutionException
             | java.util.concurrent.TimeoutException | RuntimeException failure) {
      return unavailable();
    } finally {
      capacity.release();
    }
  }

  private Ranking unavailable() {
    LoggerFactory.getLogger(SemanticRanker.class).warn("Local ranking unavailable or invalid, using inventory rules");
    return new Ranking("UNAVAILABLE", Map.of());
  }
}
