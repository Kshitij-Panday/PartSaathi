package sos.service.part;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Deterministic industrial spare-part identifier and manufacturer extractor.
 */
@Service
public class PartNumberExtractor {

  private static final int MAX_CANDIDATE_LENGTH = 20;
  private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");
  private static final Pattern TRAILING_UNIT_NUMBER =
      Pattern.compile("^(?:WT|NET|GROSS)?\\d+(?:\\.\\d+)?([A-Z]+)$");
  private static final Pattern STANDARD_OR_RATING =
      Pattern.compile("^(?:IEC|IECIEN|IEC/EN|EN\\d{4,5}|ISO\\d{4,5}|DIN\\d{3,5}|IP\\d{2}[A-Z]?|IC\\d{3}|IM[A-Z]\\d|CL[A-Z]?\\d?|WT\\d+(?:\\.\\d+)?[A-Z]*).*");
  private static final Pattern DATE_LIKE = Pattern.compile("^\\d{2,4}[-/]\\d{1,2}(?:[-/]\\d{2,4})?$");
  private static final Pattern SERIAL_LIKE = Pattern.compile("^(?:SN|S/N|SER)[-/]?\\d+$");
  private static final Pattern RECOGNIZED_BEARING_SERIES =
      Pattern.compile(
          "^(?:1[23]\\d{2}|2[23]\\d{2}|6[023489]\\d{2}|7[23]\\d{2}|30[23]\\d{2}|32[023]\\d{2}|51[12]\\d{2}|52[23]\\d{2}|22[23]\\d{2}|23[012]\\d{2})$");
  private static final Pattern POSTAL_FOLLOWING_CITY =
      Pattern.compile("^\\s*(?:NURNBERG|NÜRNBERG|ERLANGEN|MUNICH|MÜNCHEN|BERLIN|STUTTGART|GERMANY)\\b");

  private final PartExtractionConfig config;

  public PartNumberExtractor() {
    this(new PartExtractionConfig());
  }

  public PartNumberExtractor(PartExtractionConfig config) {
    this.config = config;
  }

  public PartExtractionResult extract(String rawText) {
    if (rawText == null || rawText.isBlank()) {
      return new PartExtractionResult(rawText == null ? "" : rawText, "", "", List.of(), null, List.of());
    }

    String normalized = normalizeText(rawText);
    String segmented = segmentConcatenatedTokens(normalized);
    List<String> manufacturers = extractManufacturers(segmented);
    String primaryManufacturer = manufacturers.isEmpty() ? null : manufacturers.get(0);

    List<CandidateMatch> matches = new ArrayList<>();
    collectBeltMatches(segmented, matches);
    collectRegexMatches(segmented, config.getHyphenatedOrSlashedCodePattern(), matches, true);
    collectSpaceSuffixMatches(segmented, matches);
    collectRegexMatches(segmented, config.getAlphanumericCodePattern(), matches, true);
    collectStandaloneSeriesMatches(segmented, matches);

    matches.sort(Comparator.comparingInt(CandidateMatch::start).thenComparingInt(m -> -m.end()));

    List<String> candidates = deduplicateNonOverlapping(matches);
    String primaryPart = candidates.isEmpty() ? normalized : candidates.get(0);

    return new PartExtractionResult(
        rawText, normalized, primaryPart, candidates, primaryManufacturer, manufacturers);
  }

  public String normalizeText(String rawText) {
    if (rawText == null) {
      return "";
    }
    return MULTI_WHITESPACE.matcher(rawText.strip()).replaceAll(" ").toUpperCase(Locale.ROOT);
  }

  private List<String> extractManufacturers(String normalized) {
    List<ManufacturerHit> hits = new ArrayList<>();
    for (Map.Entry<String, String> entry : config.getManufacturerAliases().entrySet()) {
      Pattern p = Pattern.compile("\\b" + Pattern.quote(entry.getKey()) + "\\b");
      Matcher m = p.matcher(normalized);
      while (m.find()) {
        hits.add(new ManufacturerHit(m.start(), m.end(), entry.getValue()));
      }
    }
    hits.sort(Comparator.comparingInt(ManufacturerHit::start).thenComparingInt(h -> -h.end()));

    Set<String> ordered = new LinkedHashSet<>();
    int lastEnd = -1;
    for (ManufacturerHit hit : hits) {
      if (hit.start() >= lastEnd) {
        ordered.add(hit.canonical());
        lastEnd = hit.end();
      }
    }
    return List.copyOf(ordered);
  }

  private void collectBeltMatches(String normalized, List<CandidateMatch> matches) {
    Matcher m = config.getBeltPattern().matcher(normalized);
    while (m.find()) {
      String code = m.group(1) + "-" + m.group(2) + " BELT";
      matches.add(new CandidateMatch(m.start(), m.end(), code));
    }
  }

  private void collectSpaceSuffixMatches(String normalized, List<CandidateMatch> matches) {
    Matcher m = config.getSpaceSuffixCodePattern().matcher(normalized);
    while (m.find()) {
      String core = m.group(1);
      String suffix = m.group(2);
      if (config.getKnownSuffixes().contains(suffix) && !isPrecededByNonPartContext(normalized, m.start())) {
        matches.add(new CandidateMatch(m.start(), m.end(), core + " " + suffix));
      }
    }
  }

  private String segmentConcatenatedTokens(String normalized) {
    String[] tokens = normalized.split(" ");
    List<String> out = new ArrayList<>(tokens.length);
    for (String token : tokens) {
      if (token.length() <= MAX_CANDIDATE_LENGTH
          || config.getHyphenatedOrSlashedCodePattern().matcher(token).matches()) {
        out.add(token);
        continue;
      }
      String split = token
          .replaceAll("(IEC(?:IEN)?\\d+)", " $1 ")
          .replaceAll("(IP\\d{2})(?=[A-Z0-9])", " $1 ")
          .replaceAll("(WT\\d+(?:\\.\\d+)?(?:KG|G|LBS?))", " $1 ")
          .replaceAll("(FS\\d{2,3}[A-Z]{0,2})", " $1 ")
          .replaceAll("(1LE[0-9A-Z]{5,15})", " $1 ")
          .replaceAll("(1AV[0-9A-Z]{4,10})", " $1 ")
          .replaceAll("^[A-Z](?=(?:1AV|1LE)\\d)", "")
          .strip();
      out.add(split);
    }
    return MULTI_WHITESPACE.matcher(String.join(" ", out)).replaceAll(" ").strip();
  }

  private void collectRegexMatches(
      String normalized, Pattern pattern, List<CandidateMatch> matches, boolean filterUnits) {
    Matcher m = pattern.matcher(normalized);
    while (m.find()) {
      String token = m.group();
      // Inventory allows 80 characters. Never substitute an inner fragment of a longer code.
      if (token.length() > (pattern == config.getHyphenatedOrSlashedCodePattern() ? 80 : MAX_CANDIDATE_LENGTH)
          || isAdjacentToHyphenOrSlash(normalized, m.start(), m.end())) {
        continue;
      }
      if (filterUnits && (isUnitOrSpecToken(token) || isPrecededByDecimal(normalized, m.start()))) {
        continue;
      }
      if (!isCoveredByExistingMatch(m.start(), m.end(), matches)) {
        matches.add(new CandidateMatch(m.start(), m.end(), token));
      }
    }
  }

  private void collectStandaloneSeriesMatches(String normalized, List<CandidateMatch> matches) {
    Matcher m = config.getStandaloneSeriesNumberPattern().matcher(normalized);
    while (m.find()) {
      int start = m.start();
      int end = m.end();
      String num = m.group(1);
      if (isCoveredByExistingMatch(start, end, matches)) {
        continue;
      }
      if (isAdjacentToHyphenOrSlash(normalized, start, end)) {
        continue;
      }
      if (isPrecededByDecimal(normalized, start) || isPrecededByNonPartContext(normalized, start)) {
        continue;
      }
      if (POSTAL_FOLLOWING_CITY.matcher(normalized.substring(end)).find()) {
        continue;
      }
      if (!RECOGNIZED_BEARING_SERIES.matcher(num).matches()) {
        continue;
      }
      matches.add(new CandidateMatch(start, end, num));
    }
  }

  private boolean isUnitOrSpecToken(String token) {
    if (DATE_LIKE.matcher(token).matches()
        || SERIAL_LIKE.matcher(token).matches()
        || STANDARD_OR_RATING.matcher(token).matches()) {
      return true;
    }
    Matcher m = TRAILING_UNIT_NUMBER.matcher(token);
    if (!m.matches()) {
      return false;
    }
    return config.getElectricalOrUnitSuffixes().contains(m.group(1));
  }

  private boolean isPrecededByDecimal(String text, int start) {
    return start >= 2 && text.charAt(start - 1) == '.' && Character.isDigit(text.charAt(start - 2));
  }

  private boolean isAdjacentToHyphenOrSlash(String text, int start, int end) {
    char prev = start > 0 ? text.charAt(start - 1) : ' ';
    char next = end < text.length() ? text.charAt(end) : ' ';
    return prev == '-' || prev == '/' || next == '-' || next == '/';
  }

  private boolean isPrecededByNonPartContext(String text, int tokenStart) {
    String prefix = text.substring(0, tokenStart).stripTrailing();
    if (prefix.isEmpty()) {
      return false;
    }
    if (prefix.endsWith("#") || prefix.endsWith(":")) {
      String beforePunct = prefix.substring(0, prefix.length() - 1).stripTrailing();
      String lastWord = lastWordOf(beforePunct);
      if (config.getNonPartContextWords().contains(lastWord) || prefix.endsWith("#")) {
        return true;
      }
    }
    return config.getNonPartContextWords().contains(lastWordOf(prefix));
  }

  private String lastWordOf(String text) {
    int idx = text.lastIndexOf(' ');
    String word = idx >= 0 ? text.substring(idx + 1) : text;
    return word.replaceAll("[^A-Z0-9]", "");
  }

  private boolean isCoveredByExistingMatch(int start, int end, List<CandidateMatch> matches) {
    for (CandidateMatch existing : matches) {
      if (start >= existing.start() && end <= existing.end()) {
        return true;
      }
    }
    return false;
  }

  private List<String> deduplicateNonOverlapping(List<CandidateMatch> matches) {
    Set<String> unique = new LinkedHashSet<>();
    int lastEnd = -1;
    for (CandidateMatch match : matches) {
      if (match.start() >= lastEnd) {
        unique.add(match.value());
        lastEnd = match.end();
      }
    }
    return List.copyOf(unique);
  }

  private record CandidateMatch(int start, int end, String value) {}

  private record ManufacturerHit(int start, int end, String canonical) {}
}
