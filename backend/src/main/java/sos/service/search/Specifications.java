package sos.service.search;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import sos.model.PartCategory;

/** Only compare named attributes within the requested component family. */
final class Specifications {
  private static final String NUMBER = "(\\d+(?:\\.\\d+)?)";
  private static final Pattern ENVELOPE = Pattern.compile(
      "\\b" + NUMBER + "\\s*[X×]\\s*" + NUMBER + "\\s*[X×]\\s*" + NUMBER + "\\s*MM\\b");

  record Result(boolean conflict, List<String> matched, List<String> unknown) {}
  private record Requirement(String key, String value, String unit) {}
  private final List<Requirement> required = new ArrayList<>();

  Specifications(PartCategory category, String text) {
    switch (category) {
      case BEARING -> {
        var envelope = ENVELOPE.matcher(text);
        if (envelope.find()) {
          require("bore", envelope.group(1), "MM");
          require("outerDiameter", envelope.group(2), "MM");
          require("width", envelope.group(3), "MM");
        }
        dimension(text, "bore", "BORE|INNER DIAMETER|ID", "MM");
        dimension(text, "outerDiameter", "OUTER DIAMETER|OD", "MM");
        dimension(text, "width", "WIDTH|WIDE", "MM");
        code(text, "closure", "(?:CLOSURE|SEAL)\\s*[:=]?\\s*(2RS|ZZ|OPEN)");
        if (text.matches(".*\\bSEALED\\b.*")) require("closure", "SEALED", "");
        code(text, "clearance", "(C[2345]|CN)");
      }
      case BELT -> {
        dimension(text, "insideLength", "INSIDE LENGTH", "IN");
        dimension(text, "length", "LENGTH|LONG", "MM");
        dimension(text, "width", "WIDTH|WIDE", "MM");
        code(text, "profile", "PROFILE\\s*[:=]?\\s*([A-Z]{1,4})");
      }
      case MOTOR -> {
        voltage(text);
        quantity(text, "power", "KW");
        quantity(text, "rpm", "RPM");
        code(text, "phase", "([13])[- ]?PHASE");
      }
      case SENSOR -> {
        voltage(text);
        dimension(text, "detectionDistance", "RANGE|DETECTION DISTANCE", "MM");
        code(text, "outputType", "(PNP|NPN)");
        code(text, "type", "(INDUCTIVE|CAPACITIVE|PHOTOELECTRIC)");
        code(text, "thread", "(M[0-9]{1,2})");
      }
      case VALVE -> {
        quantity(text, "pressureRating", "BAR");
      }
      default -> { }
    }
  }

  private void dimension(String text, String key, String names, String unit) {
    String label = "(?:" + names + ")";
    String size = NUMBER + "\\s*" + unit;
    var m = Pattern.compile("\\b(?:" + label + "\\s*[:=]?\\s*" + size + "|" + size
        + "\\s*" + label + ")\\b").matcher(text);
    while (m.find()) require(key, m.group(1) != null ? m.group(1) : m.group(2), unit);
  }

  private void voltage(String text) {
    var m = Pattern.compile("(?<![A-Z0-9.])" + NUMBER + "\\s*V(?:\\s*(AC|DC))?\\b").matcher(text);
    while (m.find()) require("voltage", m.group(1), m.group(2) == null ? "V" : "V" + m.group(2));
  }

  private void quantity(String text, String key, String unit) {
    var m = Pattern.compile("(?<![A-Z0-9.])" + NUMBER + "\\s*" + unit + "\\b").matcher(text);
    while (m.find()) require(key, m.group(1), unit);
  }

  private void code(String text, String key, String regex) {
    var m = Pattern.compile("\\b" + regex + "\\b").matcher(text);
    if (m.find()) require(key, m.group(1), "");
  }

  private void require(String key, String value, String unit) {
    var r = new Requirement(key, value, unit);
    if (!required.contains(r)) required.add(r);
  }

  Result compare(Map<String, String> specs) {
    List<String> matched = new ArrayList<>();
    List<String> unknown = new ArrayList<>();
    for (var r : required) {
      boolean known = false;
      for (var pair : specs.entrySet()) {
        String key = pair.getKey().replaceAll("[ _-]", "").toLowerCase(Locale.ROOT);
        if (key.equals("innerdiameter")) key = "bore";
        if (key.equals("sealtype")) key = "closure";
        if (!key.equalsIgnoreCase(r.key)) continue;
        String value = pair.getValue().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        boolean equal;
        if (r.unit.isEmpty()) {
          if (!value.matches("[A-Z0-9]+") || List.of("UNKNOWN", "NA", "NONE").contains(value)) continue;
          if (r.key.equals("closure") && r.value.equals("SEALED")) {
            if (List.of("ZZ", "2Z", "OPEN", "SHIELDED").contains(value))
              return new Result(true, List.of(), List.of());
            if (!List.of("SEALED", "RS", "2RS", "2RS1", "2RSH", "2RSR").contains(value)) continue;
            equal = true;
          } else {
            equal = value.equals(r.value);
          }
        } else {
          String suffix = switch (r.unit) {
            case "RPM" -> "(?:RPM)?";
            case "V", "VAC", "VDC" -> "V(?:AC|DC)?";
            default -> r.unit;
          };
          var number = Pattern.compile(NUMBER + suffix).matcher(value);
          if (!number.matches()) continue;
          equal = new BigDecimal(number.group(1)).compareTo(new BigDecimal(r.value)) == 0;
        }
        if (!equal) return new Result(true, List.of(), List.of());
        if ((r.unit.equals("VAC") || r.unit.equals("VDC")) && !value.endsWith(r.unit)) {
          if (value.endsWith("V")) continue;
          return new Result(true, List.of(), List.of());
        }
        known = true;
      }
      (known ? matched : unknown).add(r.key);
    }
    return new Result(false, matched, unknown);
  }
}
