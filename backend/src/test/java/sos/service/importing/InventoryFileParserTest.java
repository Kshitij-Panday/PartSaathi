package sos.service.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import sos.model.ImportFileType;
import sos.service.importing.InventoryFileParser.ParsedImportFile;

class InventoryFileParserTest {

  private final InventoryFileParser parser = new InventoryFileParser();

  @Test
  void parsesCsvWithBomQuotedCommasAndBlankLines() {
    String csv =
        "\uFEFFPart Number,Description,Quantity,Unit Price\n"
            + "\"6205-2RS\",\"Deep groove ball bearing, 25x52x15mm\",12,450.50\n"
            + ",,,\n"
            + "B-42 BELT,Classical V-Belt,5,210\n";

    ParsedImportFile parsed = parser.parse("stock.csv", csv.getBytes(StandardCharsets.UTF_8));

    assertEquals(ImportFileType.CSV, parsed.fileType());
    assertEquals(64, parsed.sha256Hex().length());
    assertEquals(2, parsed.rows().size());
    assertEquals("6205-2RS", parsed.rows().get(0).cellsByHeader().get("Part Number"));
    assertEquals(
        "Deep groove ball bearing, 25x52x15mm",
        parsed.rows().get(0).cellsByHeader().get("Description"));
    assertEquals("B-42 BELT", parsed.rows().get(1).cellsByHeader().get("Part Number"));
  }

  @Test
  void preservesTextFormattingAndFlagsAmbiguousExcelCells() throws Exception {
    byte[] xlsxBytes;
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Inventory");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Part Number");
      header.createCell(1).setCellValue("Quantity");

      // Row 1: Text leading-zero part number preserved cleanly
      Row r1 = sheet.createRow(1);
      r1.createCell(0).setCellValue("0045");
      r1.createCell(1).setCellValue(10);

      // Row 2: Plain integer numeric part code preserved cleanly
      Row r2 = sheet.createRow(2);
      r2.createCell(0).setCellValue(6205);
      r2.createCell(1).setCellValue(4);

      // Row 3: Scientific notation formatted numeric cell -> flagged as ambiguous
      Row r3 = sheet.createRow(3);
      Cell sciCell = r3.createCell(0);
      sciCell.setCellValue(6205);
      CellStyle sciStyle = wb.createCellStyle();
      DataFormat fmt = wb.createDataFormat();
      sciStyle.setDataFormat(fmt.getFormat("0.00E+00"));
      sciCell.setCellStyle(sciStyle);
      r3.createCell(1).setCellValue(2);

      // Row 4: Trailing .0 formatted numeric cell -> flagged as ambiguous
      Row r4 = sheet.createRow(4);
      Cell decCell = r4.createCell(0);
      decCell.setCellValue(6206);
      CellStyle decStyle = wb.createCellStyle();
      decStyle.setDataFormat(fmt.getFormat("0.0"));
      decCell.setCellStyle(decStyle);
      r4.createCell(1).setCellValue(3);

      wb.write(out);
      xlsxBytes = out.toByteArray();
    }

    ParsedImportFile parsed = parser.parse("factory_stock.xlsx", xlsxBytes);

    assertEquals(ImportFileType.XLSX, parsed.fileType());
    assertEquals(4, parsed.rows().size());

    assertEquals("0045", parsed.rows().get(0).cellsByHeader().get("Part Number"));
    assertFalse(parsed.rows().get(0).ambiguityWarnings().containsKey("Part Number"));

    assertEquals("6205", parsed.rows().get(1).cellsByHeader().get("Part Number"));
    assertFalse(parsed.rows().get(1).ambiguityWarnings().containsKey("Part Number"));

    assertTrue(parsed.rows().get(2).ambiguityWarnings().containsKey("Part Number"));
    assertTrue(parsed.rows().get(3).ambiguityWarnings().containsKey("Part Number"));
  }

  @Test
  void rejectsLegacyXlsAndUnsupportedExtensions() {
    assertThrows(
        IllegalArgumentException.class,
        () -> parser.parse("legacy.xls", "data".getBytes(StandardCharsets.UTF_8)));
    assertThrows(
        IllegalArgumentException.class,
        () -> parser.parse("notes.txt", "data".getBytes(StandardCharsets.UTF_8)));
  }
}
