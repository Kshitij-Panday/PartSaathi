package sos.service.search;

import static sos.model.CompatibilityClassification.INCOMPATIBLE;
import static sos.model.CompatibilityClassification.POTENTIAL_FUNCTIONAL_ALTERNATIVE;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.model.PartCompatibility;
import sos.repository.InventoryRepository;
import sos.repository.PartCompatibilityRepository;
import sos.service.CredibilityService;
import sos.service.part.PartNumberExtractor;
import sos.service.search.SemanticRanker.Candidate;

@Service
public class PartSearchService {
  public record Query(String query, String manufacturer, String category) {}
  public record Result(String partNumber, String manufacturer, String description, PartCategory category,
      int quantity, Double price, Map<String, String> specifications, String sellerName,
      String classification, boolean approvalRequired, PartCompatibility evidence,
      List<String> matched, List<String> unknown, String reason) {}
  public record Response(String semanticStatus, List<String> identifiers, String manufacturer,
      PartCategory category, List<Result> results) {}

  private enum Tier { EXACT, VERIFIED, REVIEW, SPELLING, DESCRIPTION }

  private record Hit(Result result, String key, Tier tier, boolean brand, int words, double credibility,
                     int distance, int id, String text) {}

  // Match the numeric designation in extracted codes, never arbitrary numbers in prose.
  private static final Pattern NUMERIC_BASE = Pattern.compile("^(\\d{4,5}?)(?=$|[- /A-Z]|2RS|2Z)");
  private static final Pattern CATEGORY = Pattern.compile(
      "\\b(BEARING|BEARIN|BERING|BEARNG|BRG|BELT|SENSOR|MOTOR|VALVE|PROXIMITY|TRANSDUCER)S?\\b");
  private static final Set<String> PRODUCT_ATTRIBUTES = Set.of("bore", "innerdiameter", "outerdiameter",
      "width", "closure", "sealtype", "clearance", "bearingtype", "loadrating", "profile", "insidelength",
      "length", "material", "power", "voltage", "rpm", "phase", "mounting", "type", "outputtype",
      "detectiondistance", "thread", "portsize", "pressurerating");
  private static final Set<String> STOP = Set.of("NEED", "FOR", "THE", "AND", "WITH", "URGENTLY",
      "FIND", "PART", "SPARE", "INDUSTRIAL", "REPLACEMENT");
  private final PartNumberExtractor extractor;
  private final InventoryRepository inventory;
  private final PartCompatibilityRepository compatibility;
  private final CredibilityService credibility;
  private final SemanticRanker ranker;

  public PartSearchService(PartNumberExtractor extractor, InventoryRepository inventory,
      PartCompatibilityRepository compatibility, CredibilityService credibility, SemanticRanker ranker) {
    this.extractor = extractor;
    this.inventory = inventory;
    this.compatibility = compatibility;
    this.credibility = credibility;
    this.ranker = ranker;
  }

  // Deliberately no transaction around the loopback call.
  public Response search(Query input) {
    if (input == null || input.query() == null || input.query().isBlank()
        || input.query().length() > 256 || input.manufacturer() != null && input.manufacturer().length() > 120
        || input.category() != null && input.category().length() > 20) {
      throw new IllegalArgumentException("Enter a search of 1 to 256 characters and valid filters");
    }
    var extraction = extractor.extract(input.query());
    String query = extraction.normalizedText();
    String filter = input.manufacturer() == null ? "" : extractor.normalizeText(input.manufacturer());
    String brand = filter.isEmpty() ? extraction.manufacturer() : filter;
    boolean explicitCategory = input.category() != null && !input.category().isBlank();
    PartCategory category = explicitCategory ? PartCategory.fromStringOrDefault(input.category()) : infer(query);
    var specs = new Specifications(category, query);
    var identifiers = new LinkedHashSet<String>();
    for (String code : extraction.candidates()) {
      if (code.matches("\\d+X\\d+X\\d+MM|[13]-PHASE")) continue;
      String prefix = extraction.manufacturer();
      if (prefix != null && code.startsWith(prefix + "-")) {
        identifiers.add(code.substring(prefix.length() + 1));
      } else {
        identifiers.add(code);
      }
    }
    if (identifiers.size() > 8) throw new IllegalArgumentException("Search up to eight identifiers at once");
    var exact = new LinkedHashSet<>(identifiers);
    exact.add(query); // Preserve literal searches even for unrecognised supplier SKUs.
    // A missing separator can suggest a spelling, never prove identity or fit.
    Set<String> spellings = new LinkedHashSet<>();
    Set<String> requestedBases = new LinkedHashSet<>();
    for (String id : identifiers) {
      spellings.add(compact(id));
      var base = NUMERIC_BASE.matcher(id);
      if (base.find()) requestedBases.add(base.group(1));
    }
    var evidence = new HashMap<String, PartCompatibility>();
    // Use the first identifier as the reference. A second code in the same query must
    // never promote a known review-only alternative or override an exclusion.
    String reference = identifiers.isEmpty() ? query : identifiers.getFirst();
    for (String id : identifiers.isEmpty() ? List.of(query) : identifiers) {
      for (var c : compatibility.findByRequestedPartNumber(id)) {
        if (id.equals(reference) || c.classification() == INCOMPATIBLE)
          evidence.merge(c.alternativePartNumber(), c, (a, b) -> a.classification() == INCOMPATIBLE ? a : b);
      }
    }
    List<String> terms = Arrays.stream(query.split("[^A-Z0-9]+"))
        .filter(t -> t.length() >= 3 && !STOP.contains(t)).distinct().toList();
    String family = category == PartCategory.OTHER ? "" : category.name();
    String term = terms.stream().filter(t -> !t.equals(family)).findFirst().orElse(family);
    if (identifiers.size() == 1 && identifiers.getFirst().length() >= 4)
      term = identifiers.getFirst().substring(0, 4);
    var rows = inventory.searchStock(exact, evidence.keySet(), family, filter, term, 96);
    List<Hit> hits = new ArrayList<>();
    for (var row : rows) {
      var item = row.item();
      String code = item.normalizedPartNumber();
      boolean direct = exact.contains(code) && !evidence.containsKey(code);
      var link = evidence.get(code);
      if (link != null && link.classification() == INCOMPATIBLE) continue;
      boolean spelling = spellings.contains(compact(code));
      // Shared seals, keywords or a brand cannot establish a different bearing size.
      // Keep explicit catalogue comparisons directional and retain their approval gates.
      if (!direct && link == null && !spelling && !requestedBases.isEmpty()) {
        var base = NUMERIC_BASE.matcher(code);
        if (!base.find() || !requestedBases.contains(base.group(1))) continue;
      }
      if ((explicitCategory || (!direct && link == null && !family.isEmpty()))
          && item.category() != category && (explicitCategory || item.category() != PartCategory.OTHER)) continue;
      var check = specs.compare(item.category() == category ? item.specifications() : Map.of());
      if (check.conflict()) continue;
      boolean sameBrand = brand != null && brand.equalsIgnoreCase(item.manufacturer());
      String text = productText(item);
      String upper = text.toUpperCase(Locale.ROOT);
      int words = (int) terms.stream().filter(upper::contains).count();
      boolean sameCategory = !family.isEmpty() && item.category() == category;
      if (!direct && link == null && !spelling && !sameCategory && !sameBrand && words == 0) continue;
      boolean review = link != null && (link.approvalRequired() || link.classification() == POTENTIAL_FUNCTIONAL_ALTERNATIVE);
      Tier tier;
      if (direct) tier = Tier.EXACT;
      else if (link != null) tier = review ? Tier.REVIEW : Tier.VERIFIED;
      else tier = spelling ? Tier.SPELLING : Tier.DESCRIPTION;
      String reason = direct ? "Same normalized part number" : link != null ? "Recorded comparison for " + link.requestedPartNumber()
          : spelling ? "Similar identifier with different separators"
          : sameBrand ? "Manufacturer match" : sameCategory ? "Same product category" : "Related inventory text";
      var result = new Result(item.partNumber(), item.manufacturer(), item.description(), item.category(),
          item.quantity(), item.price(), item.specifications(), "Seller " + item.sellerId(),
          direct ? "EXACT" : link == null ? "RELATED" : link.classification().name(), review, link,
          check.matched(), check.unknown(), reason);
      hits.add(new Hit(result, "c" + hits.size(), tier, sameBrand, words,
          credibility.calculateCredibility(row.seller()), row.seller().getKm(), item.id(), text));
    }

    boolean hasExact = hits.stream().anyMatch(h -> h.tier == Tier.EXACT);
    if (hasExact || !evidence.isEmpty()) hits.removeIf(h -> h.tier == Tier.SPELLING || h.tier == Tier.DESCRIPTION);
    else if (hits.stream().anyMatch(h -> h.tier == Tier.SPELLING)) hits.removeIf(h -> h.tier == Tier.DESCRIPTION);
    var priority = Comparator.comparing(Hit::tier)
        .thenComparingInt(h -> h.result.unknown().size())
        .thenComparing(Hit::brand, Comparator.reverseOrder());
    var lexical = Comparator.comparingInt(Hit::words).reversed();
    var tie = Comparator.comparingDouble(Hit::credibility).reversed()
        .thenComparingInt(Hit::distance).thenComparingInt(Hit::id);
    hits.sort(priority.thenComparing(lexical).thenComparing(tie));
    List<Hit> shortlist = hits.subList(0, Math.min(32, hits.size()));
    var ranking = ranker.rank(input.query(), shortlist.stream().filter(h -> h.tier == Tier.DESCRIPTION)
        .map(h -> new Candidate(h.key, h.text)).toList());
    var order = priority.thenComparingDouble(h -> -ranking.scores().getOrDefault(h.key, 0.0))
        .thenComparing(lexical).thenComparing(tie);
    return new Response(ranking.status(), List.copyOf(identifiers), brand, category,
        shortlist.stream().sorted(order).map(Hit::result).toList());
  }

  private static String compact(String code) {
    return code.replace("-", "").replace(" ", "");
  }

  private static PartCategory infer(String query) {
    var matcher = CATEGORY.matcher(query);
    String head = null;
    int end = 0;
    while (matcher.find()) {
      // "motor bearing" and "bearing for a motor" refer to the same family.
      if (head != null && query.substring(end, matcher.start()).matches(".*\\b(FOR|IN|ON|OF)\\b.*")) break;
      head = matcher.group(1);
      end = matcher.end();
    }
    if (head == null) {
      if (query.matches(".*\\b(BORE|INNER DIAMETER|OUTER DIAMETER|\\d+X\\d+X\\d+MM)\\b.*"))
        return PartCategory.BEARING;
      return PartCategory.OTHER;
    }
    return switch (head) {
      case "BEARIN", "BERING", "BEARNG", "BRG" -> PartCategory.BEARING;
      case "PROXIMITY", "TRANSDUCER" -> PartCategory.SENSOR;
      default -> PartCategory.valueOf(head);
    };
  }

  private static String productText(InventoryItem item) {
    var values = new LinkedHashSet<String>();
    if (item.manufacturer() != null) values.add(item.manufacturer());
    values.add(item.partNumber());
    if (item.description() != null) values.add(item.description());
    if (!String.join(" ", values).toUpperCase(Locale.ROOT).contains(item.category().name()))
      values.add(item.category().name());
    new TreeMap<>(item.specifications()).forEach((k, v) -> {
      if (PRODUCT_ATTRIBUTES.contains(k.replaceAll("[ _-]", "").toLowerCase(Locale.ROOT)))
        values.add(k + " " + v);
    });
    String text = String.join(" ", values);
    return text.substring(0, Math.min(text.length(), 512));
  }
}
