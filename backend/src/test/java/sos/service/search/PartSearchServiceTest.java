package sos.service.search;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import sos.model.CompatibilityClassification;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.model.PartCompatibility;
import sos.repository.memory.InMemoryInventoryRepository;
import sos.repository.memory.InMemoryPartCompatibilityRepository;
import sos.repository.memory.InMemorySellerRepository;
import sos.service.CredibilityService;
import sos.service.part.PartNumberExtractor;
import sos.service.search.PartSearchService.Query;
import sos.service.search.PartSearchService.Result;

class PartSearchServiceTest {
  private final InMemoryInventoryRepository inventory =
      new InMemoryInventoryRepository(new InMemorySellerRepository());
  private final InMemoryPartCompatibilityRepository links = new InMemoryPartCompatibilityRepository();
  private final SemanticRanker ranker = mock(SemanticRanker.class);
  private final PartSearchService service = new PartSearchService(new PartNumberExtractor(),
      inventory, links, new CredibilityService(), ranker);

  PartSearchServiceTest() {
    when(ranker.rank(anyString(), anyList())).thenReturn(
        new SemanticRanker.Ranking("RANKED", Map.of("c0", -1.0, "c3", 1.0, "c4", 1.0)));
  }

  private void add(String part, String bore, int qty, boolean active) {
    inventory.save(new InventoryItem(null, 1, "Private Supplier", part, part, "SKF", "sealed bearing",
        PartCategory.BEARING, qty, 20.0, Map.of("bore", bore), active, null));
  }

  private List<Result> search(String query) {
    return service.search(new Query(query, null, null)).results();
  }

  @Test void exactThenVerifiedThenHeldEvenWithMisleadingScores() {
    add("6206-2RS", "30mm", 3, true);
    add("EQ-123", "25mm", 3, true);
    links.save(new PartCompatibility(null, "6205-2RS", "EQ-123", PartCategory.BEARING,
        CompatibilityClassification.VERIFIED_EQUIVALENT, List.of(), List.of(), "test", "verified", false));
    var rows = search("  need SKF bearing 6205-2rs   urgently ");
    assertEquals(List.of("EXACT", "EXACT", "EXACT", "VERIFIED_EQUIVALENT",
        "POTENTIAL_FUNCTIONAL_ALTERNATIVE"), rows.stream().map(Result::classification).toList());
    assertEquals("6205-ZZ", rows.getLast().partNumber());
    assertTrue(rows.getLast().approvalRequired());
    assertTrue(rows.stream().noneMatch(r -> r.partNumber().equals("6206-2RS")));
    verify(ranker).rank(anyString(), eq(List.of()));
  }

  @Test void separatorChangesAreSuggestionsOnly() {
    add("6206-2RS", "30mm", 4, true);
    for (String q : List.of("62052RS", "6205 2RS")) {
      var results = search(q);
      assertEquals(3, results.size());
      assertTrue(results.stream().allMatch(row -> row.partNumber().equals("6205-2RS")
          && row.classification().equals("RELATED") && row.evidence() == null));
    }
  }

  @Test void multipleIdentifiersCannotPromoteAHeldMatch() {
    add("6206-2RS", "30mm", 3, true);
    var rows = search("6205-2RS or 6205-ZZ or 6206-2RS");
    assertTrue(rows.getLast().approvalRequired());
    assertEquals(4, rows.size());
  }

  @Test void knownMismatchesExcludedAndUnknownNeverCountedAsMatch() {
    add("X25A", "25.0 mm", 4, true);
    add("X30A", "30mm", 8, true);
    add("X25B", "25mm", 0, true);
    add("X25C", "25mm", 10, false);
    var rows = search("bearing 25mm bore");
    assertEquals("X25A", rows.getFirst().partNumber());
    assertEquals(List.of("bore"), rows.getFirst().matched());
    assertEquals(5, rows.size());
    assertEquals(List.of("bore"), rows.getLast().unknown());
    assertTrue(rows.stream().allMatch(r -> r.sellerName().matches("Seller \\d+")));
    assertTrue(search("X30A 25mm bore").stream().noneMatch(r -> r.partNumber().equals("X30A")));
  }

  @Test void compareOnlyRelevantUnitsAndCategories() {
    var sensor = new Specifications(PartCategory.SENSOR, "24 V INDUCTIVE SENSOR");
    assertTrue(sensor.compare(Map.of("voltage", "12V DC")).conflict());
    assertFalse(sensor.compare(Map.of("voltage", "24V DC", "type", "inductive")).conflict());
    var bearing = new Specifications(PartCategory.BEARING, "25X52X15MM");
    assertTrue(bearing.compare(Map.of("outerDiameter", "55 mm")).conflict());
    assertEquals(3, bearing.compare(Map.of("width", "0.6in")).unknown().size());
    assertTrue(new Specifications(PartCategory.BELT, "PROFILE B").compare(Map.of("profile", "A")).conflict());
    assertTrue(new Specifications(PartCategory.MOTOR, "2.2KW 1440 RPM")
        .compare(Map.of("rpm", "1500")).conflict());
  }

  @Test void sealedAndElectricalRequirementsDoNotTreatUnknownAsEvidence() {
    var seal = new Specifications(PartCategory.BEARING, "SEALED BEARING");
    assertTrue(seal.compare(Map.of("closure", "ZZ")).conflict());
    assertEquals(List.of("closure"), seal.compare(Map.of("closure", "2RS")).matched());
    assertEquals(List.of("closure"), seal.compare(Map.of()).unknown());
    var dc = new Specifications(PartCategory.SENSOR, "SENSOR 24 V DC");
    assertTrue(dc.compare(Map.of("voltage", "24VAC")).conflict());
    assertEquals(List.of("voltage"), dc.compare(Map.of("voltage", "24V")).unknown());
    assertEquals(List.of("voltage"), dc.compare(Map.of("voltage", "24V DC")).matched());
  }

  @Test void manufacturerAndCompoundCategory() {
    for (String text : List.of("industrial motor bearing", "bearing for a motor", "bearing for high-speed motor")) {
      var response = service.search(new Query("Nippon Seiko " + text, null, null));
      assertEquals(PartCategory.BEARING, response.category());
      assertEquals("NSK", response.manufacturer());
      assertTrue(response.identifiers().isEmpty());
    }
    assertTrue(search("SKF-6205-2RS").getLast().approvalRequired());
  }

  @Test void finiteShortlistAndServiceFailure() {
    for (int i = 0; i < 100; i++) add("BRG" + i, "25mm", 1, true);
    when(ranker.rank(anyString(), anyList())).thenReturn(new SemanticRanker.Ranking("UNAVAILABLE", Map.of()));
    var response = service.search(new Query("bearing", "skf", "BEARING"));
    assertEquals(32, response.results().size());
    assertEquals("UNAVAILABLE", response.semanticStatus());
    verify(ranker).rank(anyString(), argThat(items -> items.size() == 32
        && items.stream().noneMatch(c -> c.text().contains("Private Supplier"))));
    assertEquals("BRG99", search("BRG99").getFirst().partNumber());
    assertThrows(IllegalArgumentException.class, () -> search("x".repeat(257)));
  }
}
