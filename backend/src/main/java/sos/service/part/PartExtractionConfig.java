package sos.service.part;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Maintainable, configurable rules for manufacturer aliases, suffixes, non-part tokens, and part patterns.
 */
public class PartExtractionConfig {

  private final Map<String, String> manufacturerAliases;
  private final Set<String> knownSuffixes;
  private final Set<String> nonPartContextWords;
  private final Set<String> electricalOrUnitSuffixes;
  private final Pattern beltPattern;
  private final Pattern hyphenatedOrSlashedCodePattern;
  private final Pattern alphanumericCodePattern;
  private final Pattern spaceSuffixCodePattern;
  private final Pattern standaloneSeriesNumberPattern;

  public PartExtractionConfig() {
    this(
        defaultManufacturerAliases(),
        defaultKnownSuffixes(),
        defaultNonPartContextWords(),
        defaultUnitSuffixes(),
        Pattern.compile("\\b([A-Z]{1,3})-?(\\d{2,4})\\s+(?:V-?)?BELT\\b"),
        Pattern.compile("\\b(?=[A-Z0-9/-]*[A-Z])(?=[A-Z0-9/-]*\\d)(?:[A-Z0-9]{2,}(?:[-/][A-Z0-9]+)+|[A-Z](?:[-/][A-Z0-9]+){2,})\\b"),
        Pattern.compile("\\b(?=[A-Z0-9]*[A-Z])(?=[A-Z0-9]*\\d)[A-Z0-9]{4,20}\\b"),
        Pattern.compile("\\b(\\d{4,5})\\s+([A-Z0-9]{1,5})\\b"),
        Pattern.compile("\\b(\\d{4,5})\\b"));
  }

  public PartExtractionConfig(
      Map<String, String> manufacturerAliases,
      Set<String> knownSuffixes,
      Set<String> nonPartContextWords,
      Set<String> electricalOrUnitSuffixes,
      Pattern beltPattern,
      Pattern hyphenatedOrSlashedCodePattern,
      Pattern alphanumericCodePattern,
      Pattern spaceSuffixCodePattern,
      Pattern standaloneSeriesNumberPattern) {
    this.manufacturerAliases = Map.copyOf(manufacturerAliases);
    this.knownSuffixes = Set.copyOf(knownSuffixes);
    this.nonPartContextWords = Set.copyOf(nonPartContextWords);
    this.electricalOrUnitSuffixes = Set.copyOf(electricalOrUnitSuffixes);
    this.beltPattern = beltPattern;
    this.hyphenatedOrSlashedCodePattern = hyphenatedOrSlashedCodePattern;
    this.alphanumericCodePattern = alphanumericCodePattern;
    this.spaceSuffixCodePattern = spaceSuffixCodePattern;
    this.standaloneSeriesNumberPattern = standaloneSeriesNumberPattern;
  }

  public Map<String, String> getManufacturerAliases() {
    return manufacturerAliases;
  }

  public Set<String> getKnownSuffixes() {
    return knownSuffixes;
  }

  public Set<String> getNonPartContextWords() {
    return nonPartContextWords;
  }

  public Set<String> getElectricalOrUnitSuffixes() {
    return electricalOrUnitSuffixes;
  }

  public Pattern getBeltPattern() {
    return beltPattern;
  }

  public Pattern getHyphenatedOrSlashedCodePattern() {
    return hyphenatedOrSlashedCodePattern;
  }

  public Pattern getAlphanumericCodePattern() {
    return alphanumericCodePattern;
  }

  public Pattern getSpaceSuffixCodePattern() {
    return spaceSuffixCodePattern;
  }

  public Pattern getStandaloneSeriesNumberPattern() {
    return standaloneSeriesNumberPattern;
  }

  private static Map<String, String> defaultManufacturerAliases() {
    Map<String, String> aliases = new LinkedHashMap<>();
    aliases.put("SVENSKA KULLAGERFABRIKEN", "SKF");
    aliases.put("SKF", "SKF");
    aliases.put("NIPPON SEIKO", "NSK");
    aliases.put("NSK", "NSK");
    aliases.put("SCHAEFFLER FAG", "FAG");
    aliases.put("SCHAEFFLER", "FAG");
    aliases.put("FAG", "FAG");
    aliases.put("INA", "INA");
    aliases.put("NTN", "NTN");
    aliases.put("TIMKEN", "TIMKEN");
    aliases.put("JTEKT", "KOYO");
    aliases.put("KOYO", "KOYO");
    aliases.put("NACHI", "NACHI");
    aliases.put("NBC", "NBC");
    aliases.put("HIWIN", "HIWIN");
    aliases.put("THK", "THK");
    aliases.put("IKO", "IKO");
    aliases.put("MISUMI", "MISUMI");
    aliases.put("GATES", "GATES");
    aliases.put("FENNER INDIA", "FENNER");
    aliases.put("FENNER", "FENNER");
    aliases.put("OPTIBELT", "OPTIBELT");
    aliases.put("CONTITECH", "CONTITECH");
    aliases.put("PIX", "PIX");
    aliases.put("SIEMENS", "SIEMENS");
    aliases.put("ABB", "ABB");
    aliases.put("OMRON", "OMRON");
    aliases.put("SCHNEIDER ELECTRIC", "SCHNEIDER");
    aliases.put("SCHNEIDER", "SCHNEIDER");
    aliases.put("BOSCH REXROTH", "BOSCH REXROTH");
    aliases.put("REXROTH", "BOSCH REXROTH");
    aliases.put("BOSCH", "BOSCH");
    aliases.put("FESTO", "FESTO");
    aliases.put("SMC", "SMC");
    aliases.put("ALLEN-BRADLEY", "ALLEN-BRADLEY");
    aliases.put("ALLEN BRADLEY", "ALLEN-BRADLEY");
    return aliases;
  }

  private static Set<String> defaultKnownSuffixes() {
    return Set.of(
        "C2", "C3", "C4", "C5", "CN",
        "P4", "P5", "P6",
        "2RS", "2RS1", "2RSH", "2RSR", "RS",
        "2Z", "ZZ", "2ZR", "Z",
        "OPEN", "NR", "N", "E", "ECP", "ECJ", "ECM", "EM", "ETN9", "TN9", "TVH",
        "W33", "K", "K30", "M", "MA", "MB", "HT", "VT", "UU", "LUU");
  }

  private static Set<String> defaultNonPartContextWords() {
    return Set.of(
        "QTY", "QUANTITY", "PCS", "PIECES", "PIECE", "NOS", "UNITS",
        "RS", "INR", "USD", "EUR", "PRICE", "COST", "BUDGET",
        "YEAR", "YR", "DATE", "MFG", "DOM",
        "SERIAL", "SR", "SN", "S/N",
        "PHONE", "MOBILE", "MOB", "TEL", "CALL", "CONTACT",
        "PIN", "ZIP", "POSTAL", "PLZ", "POST", "ADDRESS", "ADDR", "D", "DE",
        "ORDER", "INV", "INVOICE", "PO", "BILL", "REF",
        "KM", "KMS", "HRS", "HR", "HOURS", "HOUR", "MINS", "MIN", "MINUTES", "SEC", "SECONDS",
        "DAY", "DAYS");
  }

  private static Set<String> defaultUnitSuffixes() {
    return Set.of(
        "MM", "CM", "M", "KM", "INCH", "IN",
        "KG", "G", "MG", "LB", "LBS",
        "V", "VAC", "VDC", "KV", "MV",
        "A", "MA", "AMP", "AMPS",
        "W", "KW", "MW", "HP",
        "HZ", "KHZ", "MHZ",
        "RPM", "BAR", "PSI", "KPA", "MPA",
        "L", "ML", "CC",
        "HR", "HRS", "MIN", "MINS", "SEC", "SECS");
  }
}
