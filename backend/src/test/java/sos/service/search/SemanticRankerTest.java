package sos.service.search;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SemanticRankerTest {
  private HttpServer server;
  private String url;
  private final List<SemanticRanker.Candidate> batch = List.of(
      new SemanticRanker.Candidate("c1", "bearing"), new SemanticRanker.Candidate("c2", "belt"));

  @BeforeEach void setup() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    url = "http://127.0.0.1:" + server.getAddress().getPort();
    server.start();
  }

  @AfterEach void stop() {
    server.stop(0);
  }

  private void respond(String rows, int status, int delay) {
    server.createContext("/rank", exchange -> {
      try (exchange) {
        exchange.getRequestBody().readAllBytes();
        var bytes = ("{\"model\":\"" + SemanticRanker.MODEL + "\",\"results\":" + rows + "}")
            .getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try {
          Thread.sleep(delay);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
        exchange.getResponseBody().write(bytes);
      }
    });
  }

  private SemanticRanker.Ranking rank(int ms) {
    return new SemanticRanker(new ObjectMapper(), true, url, ms).rank("bearing", batch);
  }

  @Test void mapsReorderedIds() {
    respond("""
        [{"id":"c2","similarity":-0.1},{"id":"c1","similarity":0.7}]
        """, 200, 0);
    assertEquals(Map.of("c1", .7, "c2", -.1), rank(1000).scores());
  }

  @Test void rejectsPartialUnknownDuplicateAndInvalidData() {
    for (String data : List.of("not_json", "[]", "[{\"id\":\"c1\",\"similarity\":1}]",
        "[{\"id\":\"c1\",\"similarity\":1},{\"id\":\"c1\",\"similarity\":1}]",
        "[{\"id\":\"c1\",\"similarity\":1},{\"id\":\"other\",\"similarity\":1}]",
        "[{\"id\":\"c1\",\"similarity\":2},{\"id\":\"c2\",\"similarity\":0}]",
        "[{\"id\":\"c1\",\"similarity\":\"1\"},{\"id\":\"c2\",\"similarity\":0}]")) {
      respond(data, 200, 0);
      assertEquals("UNAVAILABLE", rank(1000).status());
      server.removeContext("/rank");
    }
  }

  @Test void loadingAndOfflineAndDisabled() {
    respond("[]", 503, 0);
    assertEquals("UNAVAILABLE", rank(500).status());
    server.stop(0);
    assertEquals("UNAVAILABLE", rank(500).status());
    assertEquals("DISABLED", new SemanticRanker(new ObjectMapper(), false, url, 500).rank("test", batch).status());
    url = "http://example.invalid:8001";
    assertEquals("UNAVAILABLE", rank(500).status());
  }

  @Test void slowBodyTimesOut() {
    respond("[]", 200, 700);
    long start = System.nanoTime();
    assertEquals("UNAVAILABLE", rank(100).status());
    assertTrue(System.nanoTime() - start < 600_000_000L);
  }
}
