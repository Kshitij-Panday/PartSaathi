package sos.service.importing;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import sos.model.ImportFileType;

/**
 * Parses CSV and Excel (.xlsx) files into normalized header lists and preserved raw row maps,
 * computing SHA-256 digests and flagging ambiguous Excel cell formatting without inventing digits.
 */
@Component
public class InventoryFileParser {

  public static final int MAX_DATA_ROWS = 5000;

  static {
    ZipSecureFile.setMinInflateRatio(0.01d);
  }

  public record ParsedRow(
      int rowNumber, Map<String, String> cellsByHeader, Map<String, String> ambiguityWarnings) {}

  public record ParsedImportFile(
      String fileName,
      ImportFileType fileType,
      String sha256Hex,
      List<String> headers,
      List<ParsedRow> rows) {}

  public ParsedImportFile parse(String originalFilename, byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw new IllegalArgumentException("Uploaded file is empty");
    }
    String safeName =
        originalFilename == null || originalFilename.isBlank()
            ? "upload"
            : originalFilename.trim();
    ImportFileType fileType = detectFileType(safeName);
    String sha256 = sha256Hex(bytes);

    return switch (fileType) {
      case CSV -> parseCsv(safeName, sha256, bytes);
      case XLSX -> parseXlsx(safeName, sha256, bytes);
    };
  }

  private ImportFileType detectFileType(String fileName) {
    String lower = fileName.toLowerCase(Locale.ROOT);
    if (lower.endsWith(".csv")) {
      return ImportFileType.CSV;
    }
    if (lower.endsWith(".xlsx")) {
      return ImportFileType.XLSX;
    }
    if (lower.endsWith(".xls")) {
      throw new IllegalArgumentException(
          "Legacy .xls format is not supported. Please save the workbook as .xlsx or .csv.");
    }
    throw new IllegalArgumentException(
        "Unsupported file format for '" + fileName + "'. Only .csv and .xlsx files are supported.");
  }

  private ParsedImportFile parseCsv(String fileName, String sha256, byte[] bytes) {
    String text = new String(bytes, StandardCharsets.UTF_8);
    if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
      text = text.substring(1);
    }

    CSVFormat format =
        CSVFormat.DEFAULT
            .builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setIgnoreSurroundingSpaces(true)
            .setTrim(true)
            .build();

    try (Reader reader = new InputStreamReader(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
        CSVParser parser = format.parse(reader)) {

      List<String> headers = deduplicateHeaders(parser.getHeaderNames());
      if (headers.isEmpty()) {
        throw new IllegalArgumentException("CSV file does not contain a header row");
      }

      List<ParsedRow> rows = new ArrayList<>();
      int rowNum = 0;
      for (CSVRecord record : parser) {
        Map<String, String> map = new LinkedHashMap<>();
        boolean anyValue = false;
        for (int i = 0; i < headers.size(); i++) {
          String val = i < record.size() ? safeTrim(record.get(i)) : "";
          map.put(headers.get(i), val);
          if (!val.isEmpty()) {
            anyValue = true;
          }
        }
        if (!anyValue) {
          continue;
        }
        rowNum++;
        if (rowNum > MAX_DATA_ROWS) {
          throw new IllegalArgumentException(
              "Import exceeds maximum allowed row limit (" + MAX_DATA_ROWS + " rows)");
        }
        rows.add(new ParsedRow(rowNum, Map.copyOf(map), Map.of()));
      }

      if (rows.isEmpty()) {
        throw new IllegalArgumentException("CSV file contains no data rows");
      }
      return new ParsedImportFile(fileName, ImportFileType.CSV, sha256, headers, List.copyOf(rows));
    } catch (IOException ex) {
      throw new IllegalArgumentException("Unable to read CSV file: " + ex.getMessage());
    }
  }

  private ParsedImportFile parseXlsx(String fileName, String sha256, byte[] bytes) {
    try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
      if (workbook.getNumberOfSheets() == 0) {
        throw new IllegalArgumentException("Excel workbook contains no sheets");
      }
      Sheet sheet = workbook.getSheetAt(0);
      DataFormatter formatter = new DataFormatter(Locale.US);
      FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

      Row headerRow = null;
      int headerRowIdx = -1;
      for (int r = sheet.getFirstRowNum(); r <= sheet.getLastRowNum(); r++) {
        Row candidate = sheet.getRow(r);
        if (candidate != null && hasAnyCellValue(candidate, formatter, evaluator)) {
          headerRow = candidate;
          headerRowIdx = r;
          break;
        }
      }

      if (headerRow == null) {
        throw new IllegalArgumentException("Excel sheet is empty");
      }

      int lastCol = headerRow.getLastCellNum();
      List<String> rawHeaders = new ArrayList<>();
      List<Integer> colIndices = new ArrayList<>();
      for (int c = 0; c < lastCol; c++) {
        Cell cell = headerRow.getCell(c);
        String header = cell == null ? "" : safeTrim(formatter.formatCellValue(cell, evaluator));
        if (!header.isEmpty()) {
          rawHeaders.add(header);
          colIndices.add(c);
        }
      }

      List<String> headers = deduplicateHeaders(rawHeaders);
      if (headers.isEmpty()) {
        throw new IllegalArgumentException("Excel header row contains no column names");
      }

      List<ParsedRow> rows = new ArrayList<>();
      int rowNum = 0;
      for (int r = headerRowIdx + 1; r <= sheet.getLastRowNum(); r++) {
        Row row = sheet.getRow(r);
        if (row == null) {
          continue;
        }

        Map<String, String> cellMap = new LinkedHashMap<>();
        Map<String, String> ambiguities = new LinkedHashMap<>();
        boolean anyValue = false;

        for (int i = 0; i < headers.size(); i++) {
          String header = headers.get(i);
          int colIndex = colIndices.get(i);
          Cell cell = row.getCell(colIndex);
          String formatted =
              cell == null ? "" : safeTrim(formatter.formatCellValue(cell, evaluator));
          cellMap.put(header, formatted);
          if (!formatted.isEmpty()) {
            anyValue = true;
            String ambiguity = detectExcelAmbiguity(cell, formatted);
            if (ambiguity != null) {
              ambiguities.put(header, ambiguity);
            }
          }
        }

        if (!anyValue) {
          continue;
        }
        rowNum++;
        if (rowNum > MAX_DATA_ROWS) {
          throw new IllegalArgumentException(
              "Import exceeds maximum allowed row limit (" + MAX_DATA_ROWS + " rows)");
        }
        rows.add(new ParsedRow(rowNum, Map.copyOf(cellMap), Map.copyOf(ambiguities)));
      }

      if (rows.isEmpty()) {
        throw new IllegalArgumentException("Excel sheet contains no data rows");
      }
      return new ParsedImportFile(
          fileName, ImportFileType.XLSX, sha256, headers, List.copyOf(rows));
    } catch (IllegalArgumentException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new IllegalArgumentException("Unable to read Excel (.xlsx) file: " + ex.getMessage());
    }
  }

  private String detectExcelAmbiguity(Cell cell, String formatted) {
    CellType effectiveType = cell.getCellType();
    if (effectiveType == CellType.FORMULA) {
      effectiveType = cell.getCachedFormulaResultType();
    }
    if (effectiveType == CellType.ERROR) {
      return "Excel formula error in cell (" + formatted + ")";
    }
    if (effectiveType == CellType.NUMERIC) {
      if (DateUtil.isCellDateFormatted(cell)) {
        return "Excel formatted cell as a date ('"
            + formatted
            + "'); format part numbers as text to avoid corruption";
      }
      if (formatted.matches(".*[Ee][+-]?\\d+.*")) {
        return "Excel formatted numeric value in scientific notation ('"
            + formatted
            + "'); verify part number manually";
      }
      if (formatted.matches("^-?\\d+\\.0+$")) {
        return "Excel formatted numeric value with trailing decimals ('"
            + formatted
            + "'); verify part number manually";
      }
    }
    return null;
  }

  private boolean hasAnyCellValue(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
    for (int c = 0; c < row.getLastCellNum(); c++) {
      Cell cell = row.getCell(c);
      if (cell != null && !safeTrim(formatter.formatCellValue(cell, evaluator)).isEmpty()) {
        return true;
      }
    }
    return false;
  }

  private List<String> deduplicateHeaders(List<String> rawHeaders) {
    List<String> result = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String h : rawHeaders) {
      String clean = safeTrim(h);
      if (clean.isEmpty()) {
        continue;
      }
      String unique = clean;
      int suffix = 2;
      while (!seen.add(unique)) {
        unique = clean + " (" + suffix++ + ")";
      }
      result.add(unique);
    }
    return List.copyOf(result);
  }

  private String safeTrim(String val) {
    return val == null ? "" : val.trim();
  }

  private String sha256Hex(byte[] bytes) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }
}
