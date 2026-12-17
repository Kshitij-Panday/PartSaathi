package sos.service.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ImportHeaderMapperTest {

  private final ImportHeaderMapper mapper = new ImportHeaderMapper();

  @Test
  void autoDetectsCommonColumnSynonyms() {
    List<String> headers =
        List.of("Item Code", "Item Name", "Make", "Available Qty", "Unit Price", "Type", "Specs");

    Map<String, String> mapping = mapper.buildMapping(headers, null);

    assertEquals("Item Code", mapping.get(ImportHeaderMapper.FIELD_PART_NUMBER));
    assertEquals("Item Name", mapping.get(ImportHeaderMapper.FIELD_DESCRIPTION));
    assertEquals("Make", mapping.get(ImportHeaderMapper.FIELD_MANUFACTURER));
    assertEquals("Available Qty", mapping.get(ImportHeaderMapper.FIELD_QUANTITY));
    assertEquals("Unit Price", mapping.get(ImportHeaderMapper.FIELD_PRICE));
    assertEquals("Type", mapping.get(ImportHeaderMapper.FIELD_CATEGORY));
    assertEquals("Specs", mapping.get(ImportHeaderMapper.FIELD_SPECIFICATIONS));
  }

  @Test
  void appliesExplicitOverridesAndSpecificationColumnMappings() {
    List<String> headers = List.of("ColA", "ColB", "BoreSize");

    Map<String, String> mapping =
        mapper.buildMapping(
            headers,
            Map.of(
                "partNumber", "ColA",
                "quantity", "ColB",
                "spec.bore", "BoreSize"));

    assertEquals("ColA", mapping.get("partNumber"));
    assertEquals("ColB", mapping.get("quantity"));
    assertEquals("BoreSize", mapping.get("spec.bore"));
  }

  @Test
  void rejectsUnknownHeaderInOverride() {
    assertThrows(
        IllegalArgumentException.class,
        () -> mapper.buildMapping(List.of("SKU", "Qty"), Map.of("partNumber", "NonExistent")));
  }
}
