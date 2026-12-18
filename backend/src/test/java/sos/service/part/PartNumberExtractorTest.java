package sos.service.part;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PartNumberExtractorTest {

  private final PartNumberExtractor extractor = new PartNumberExtractor();

  @Test
  void preservesLongCodesAndManufacturerContext() {
    var r = extractor.extract("Need Siemens ATG-SMOKE-08EA4BB0-001 and 3RG4012");
    assertEquals(List.of("ATG-SMOKE-08EA4BB0-001", "3RG4012"), r.candidates());
    assertEquals("SIEMENS", r.manufacturer());
    assertEquals("A-1234567890-42", extractor.extract("A-1234567890-42").primaryPart());
    assertTrue(extractor.extract("Find a sealed bearing for industrial motor").candidates().isEmpty());
  }

  @Test
  void extractsStandardBearingNumbersWithManufacturer() {
    PartExtractionResult skf = extractor.extract("SKF 6205");
    assertEquals("6205", skf.primaryPart());
    assertEquals(List.of("6205"), skf.candidates());
    assertEquals("SKF", skf.manufacturer());

    PartExtractionResult fag = extractor.extract("FAG 6304");
    assertEquals("6304", fag.primaryPart());
    assertEquals(List.of("6304"), fag.candidates());
    assertEquals("FAG", fag.manufacturer());
  }

  @Test
  void extractsHyphenatedSuffixesAndPreservesHyphens() {
    PartExtractionResult r1 = extractor.extract("need bearing 6205-2RS urgently");
    assertEquals("6205-2RS", r1.primaryPart());
    assertEquals(List.of("6205-2RS"), r1.candidates());
    assertNull(r1.manufacturer());

    PartExtractionResult r2 = extractor.extract("NSK 6205-2RS");
    assertEquals("6205-2RS", r2.primaryPart());
    assertEquals("NSK", r2.manufacturer());

    PartExtractionResult r3 = extractor.extract("replacement 6304-ZZ and B-42 belt");
    assertEquals("6304-ZZ", r3.primaryPart());
    assertEquals(List.of("6304-ZZ", "B-42 BELT"), r3.candidates());
  }

  @Test
  void extractsSpaceSeparatedSuffixes() {
    PartExtractionResult result = extractor.extract("need 6203   c3 bearing");
    assertEquals("6203 C3", result.primaryPart());
    assertEquals(List.of("6203 C3"), result.candidates());
  }

  @Test
  void extractsNonFourDigitIdentifiers() {
    PartExtractionResult lm = extractor.extract("linear bearing lm8uu");
    assertEquals("LM8UU", lm.primaryPart());
    assertEquals(List.of("LM8UU"), lm.candidates());

    PartExtractionResult pillow = extractor.extract("housing UCP204 or 608ZZ");
    assertEquals(List.of("UCP204", "608ZZ"), pillow.candidates());

    PartExtractionResult tapered = extractor.extract("tapered roller 32005");
    assertEquals("32005", tapered.primaryPart());
  }

  @Test
  void resolvesManufacturerAliases() {
    assertEquals("SKF", extractor.extract("Svenska Kullagerfabriken 6205-2RS").manufacturer());
    assertEquals("NSK", extractor.extract("Nippon Seiko 6304-ZZ").manufacturer());
    assertEquals("FAG", extractor.extract("Schaeffler 6203 C3").manufacturer());
    assertEquals("KOYO", extractor.extract("JTEKT 6205").manufacturer());
    assertEquals("FENNER", extractor.extract("Fenner India B-42 belt").manufacturer());
  }

  @Test
  void extractsMultipleCandidateIdentifiersInOrder() {
    PartExtractionResult result =
        extractor.extract("Need NSK 6205-2RS or FAG 6304-ZZ or LM8UU urgently");
    assertEquals("6205-2RS", result.primaryPart());
    assertEquals(List.of("6205-2RS", "6304-ZZ", "LM8UU"), result.candidates());
    assertEquals("NSK", result.manufacturer());
    assertEquals(List.of("NSK", "FAG"), result.manufacturers());
  }

  @Test
  void normalizesMixedCaseAndExtraWhitespaceWhilePreservingOriginalText() {
    String raw = "   need   skf   bearing\t\n 6205-2rs   urgently  ";
    PartExtractionResult result = extractor.extract(raw);
    assertEquals(raw, result.originalText());
    assertEquals("NEED SKF BEARING 6205-2RS URGENTLY", result.normalizedText());
    assertEquals("6205-2RS", result.primaryPart());
    assertEquals("SKF", result.manufacturer());
  }

  @Test
  void avoidsTreatingArbitraryNumbersOrUnitsAsPartNumbers() {
    PartExtractionResult noPart =
        extractor.extract("need 5 pieces motor 24V 50Hz qty 1500 price 4500 year 2026 phone 9876543210");
    assertFalse(noPart.hasIdentifiedPart());
    assertTrue(noPart.candidates().isEmpty());
    assertEquals(noPart.normalizedText(), noPart.primaryPart());

    PartExtractionResult descriptionOnly = extractor.extract("Need a replacement proximity sensor");
    assertFalse(descriptionOnly.hasIdentifiedPart());
    assertEquals("NEED A REPLACEMENT PROXIMITY SENSOR", descriptionOnly.primaryPart());
  }

  @Test
  void handlesEmptyAndNullInputsGracefully() {
    PartExtractionResult nullResult = extractor.extract(null);
    assertEquals("", nullResult.originalText());
    assertEquals("", nullResult.normalizedText());
    assertEquals("", nullResult.primaryPart());
    assertTrue(nullResult.candidates().isEmpty());
    assertNull(nullResult.manufacturer());

    PartExtractionResult blankResult = extractor.extract("   \t\n  ");
    assertEquals("   \t\n  ", blankResult.originalText());
    assertEquals("", blankResult.normalizedText());
    assertEquals("", blankResult.primaryPart());
    assertTrue(blankResult.candidates().isEmpty());
  }

  @Test
  void handlesSiemensNameplateAndAdjacentOcrTokensWithoutSpecFalsePositives() {
    PartExtractionResult spaced =
        extractor.extract(
            "SIEMENS IECIEN60034 1AV2083C 1LE10010DC322AA4 IP55 FS80M WT13kg 230 0.55 935 Date 2024-05-12 SN-987654");
    assertEquals("SIEMENS", spaced.manufacturer());
    assertEquals(List.of("1AV2083C", "1LE10010DC322AA4", "FS80M"), spaced.candidates());

    PartExtractionResult concatenated =
        extractor.extract(
            "SIEMENS D-90441 Nürnberg IECIEN6003490441 N1AV2083C1LE10010DC322AA4IP55FS80MWT13KG50501135 5050 1135 90441");
    assertEquals("SIEMENS", concatenated.manufacturer());
    assertEquals(List.of("1AV2083C", "1LE10010DC322AA4", "FS80M"), concatenated.candidates());
  }
}
