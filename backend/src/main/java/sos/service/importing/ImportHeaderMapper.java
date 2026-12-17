package sos.service.importing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Maps spreadsheet/CSV header variations to canonical inventory fields and specification keys.
 */
@Component
public class ImportHeaderMapper {

  public static final String FIELD_PART_NUMBER = "partNumber";
  public static final String FIELD_DESCRIPTION = "description";
  public static final String FIELD_MANUFACTURER = "manufacturer";
  public static final String FIELD_QUANTITY = "quantity";
  public static final String FIELD_PRICE = "price";
  public static final String FIELD_CATEGORY = "category";
  public static final String FIELD_SPECIFICATIONS = "specifications";
  public static final String SPEC_PREFIX = "spec.";

  private static final Set<String> CANONICAL_FIELDS =
      Set.of(
          FIELD_PART_NUMBER,
          FIELD_DESCRIPTION,
          FIELD_MANUFACTURER,
          FIELD_QUANTITY,
          FIELD_PRICE,
          FIELD_CATEGORY,
          FIELD_SPECIFICATIONS);

  private static final Map<String, List<String>> HEADER_SYNONYMS =
      Map.of(
          FIELD_PART_NUMBER,
          List.of(
              "part number",
              "part no",
              "partno",
              "part code",
              "item code",
              "item no",
              "sku",
              "material code",
              "catalog no",
              "catalogue no",
              "model no",
              "part"),
          FIELD_DESCRIPTION,
          List.of(
              "description",
              "item name",
              "part name",
              "item description",
              "particulars",
              "component name",
              "title",
              "name"),
          FIELD_MANUFACTURER,
          List.of("manufacturer", "brand", "make", "oem", "mfr", "company"),
          FIELD_QUANTITY,
          List.of(
              "quantity",
              "qty",
              "stock",
              "available qty",
              "available quantity",
              "stock qty",
              "on hand",
              "balance",
              "count",
              "units"),
          FIELD_PRICE,
          List.of("price", "unit price", "rate", "mrp", "cost", "unit cost", "amount"),
          FIELD_CATEGORY,
          List.of("category", "type", "component category", "group", "part category"),
          FIELD_SPECIFICATIONS,
          List.of("specifications", "specification", "specs", "technical specs", "attributes"));

  public Map<String, String> buildMapping(
      List<String> headers, Map<String, String> explicitOverrides) {
    Map<String, String> result = new LinkedHashMap<>();

    // Auto-detect canonical fields in priority order, picking the first matching header per target.
    for (String header : headers) {
      String normalized = normalizeHeader(header);
      if (normalized.isEmpty()) {
        continue;
      }
      String matched = matchCanonicalField(normalized);
      if (matched != null && !result.containsKey(matched)) {
        result.put(matched, header);
      }
    }

    if (explicitOverrides != null) {
      for (Map.Entry<String, String> entry : explicitOverrides.entrySet()) {
        String target = entry.getKey() == null ? "" : entry.getKey().trim();
        String sourceHeader = entry.getValue() == null ? "" : entry.getValue().trim();
        if (target.isEmpty()) {
          continue;
        }
        if (!CANONICAL_FIELDS.contains(target) && !target.startsWith(SPEC_PREFIX)) {
          throw new IllegalArgumentException("Unsupported column mapping target: " + target);
        }
        if (sourceHeader.isEmpty()) {
          result.remove(target);
        } else {
          if (!headers.contains(sourceHeader)) {
            throw new IllegalArgumentException(
                "Mapped header '" + sourceHeader + "' does not exist in uploaded file");
          }
          result.put(target, sourceHeader);
        }
      }
    }

    return Map.copyOf(result);
  }

  private String matchCanonicalField(String normalizedHeader) {
    for (Map.Entry<String, List<String>> entry : HEADER_SYNONYMS.entrySet()) {
      for (String synonym : entry.getValue()) {
        if (normalizedHeader.equals(synonym)) {
          return entry.getKey();
        }
      }
    }
    for (Map.Entry<String, List<String>> entry : HEADER_SYNONYMS.entrySet()) {
      for (String synonym : entry.getValue()) {
        if (synonym.length() >= 4 && normalizedHeader.contains(synonym)) {
          return entry.getKey();
        }
      }
    }
    return null;
  }

  public static String normalizeHeader(String raw) {
    if (raw == null) {
      return "";
    }
    return raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
  }
}
