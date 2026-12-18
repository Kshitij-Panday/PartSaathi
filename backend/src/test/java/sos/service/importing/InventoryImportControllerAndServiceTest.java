package sos.service.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import sos.dto.request.ConfirmInventoryImportRequest;
import sos.dto.response.InventoryImportCommitResponse;
import sos.dto.response.InventoryImportPreviewResponse;
import sos.model.ImportBatchStatus;
import sos.model.InventoryImportBatch;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.repository.InventoryImportRepository;
import sos.repository.InventoryRepository;
import sos.service.SupplierIdentityResolver;
import sos.service.part.PartNumberExtractor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class InventoryImportControllerAndServiceTest {

  @Autowired private MockMvc mockMvc;
  private final sos.auth.Sessions.User supplier = new sos.auth.Sessions.User("factory", "supplier", 1);
  @Autowired private ObjectMapper objectMapper;
  @Autowired private InventoryRepository inventoryRepository;
  @Autowired private InventoryImportRepository importRepository;
  @Autowired private InventoryImportService importService;
  @Autowired private InventoryFileParser fileParser;
  @Autowired private ImportHeaderMapper headerMapper;
  @Autowired private SupplierIdentityResolver supplierIdentityResolver;
  @Autowired private PartNumberExtractor partNumberExtractor;

  @Test
  void importRequiresAuthenticatedSupplierAndRejectsOtherSellerIds() throws Exception {
    mockMvc.perform(get("/inventory/import/seller/1")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/inventory/import/seller/1")
        .sessionAttr("account", new sos.auth.Sessions.User("buyer", "buyer", 1)))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/inventory/import/seller/2").sessionAttr("account", supplier))
        .andExpect(status().isForbidden());
    mockMvc.perform(multipart("/inventory/import/preview")
        .file("file", "Part Number,Quantity\nX,1".getBytes(StandardCharsets.UTF_8))
        .param("sellerId", "2").sessionAttr("account", supplier).header("X-PartSaathi", "1"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/inventory/import/1/confirm").sessionAttr("account", supplier)
        .header("X-PartSaathi", "1").contentType(MediaType.APPLICATION_JSON)
        .content("{\"sellerId\":2}")).andExpect(status().isForbidden());
  }

  @Test
  void previewAndPartialValidImportCommitLeavesInvalidRowsUncommitted() throws Exception {
    int countBefore = inventoryRepository.findBySellerId(1, true).size();

    String csv =
        "SKU,Item Name,Make,Stock,Unit Price,Category,Specifications\n"
            + "6305-2rs,Deep groove bearing,SKF,5,720,BEARING,bore:25mm;closure:2RS\n"
            + "6305-2RS,Duplicate inside file,SKF,2,700,BEARING,\n"
            + "6306-2RS,Negative qty row,FAG,-3,800,BEARING,\n"
            + ",Missing SKU row,SKF,4,500,BEARING,\n";

    MockMultipartFile file =
        new MockMultipartFile("file", "batch1.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

    MvcResult previewResult =
        mockMvc
            .perform(multipart("/inventory/import/preview").file(file).param("sellerId", "1")
                .sessionAttr("account", supplier).header("X-PartSaathi", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PENDING_CONFIRMATION"))
            .andExpect(jsonPath("$.summary.totalRows").value(4))
            .andExpect(jsonPath("$.summary.validNewCount").value(1))
            .andExpect(jsonPath("$.summary.duplicateCount").value(1))
            .andExpect(jsonPath("$.summary.invalidCount").value(2))
            .andReturn();

    // Preview must never modify inventory_items.
    assertEquals(countBefore, inventoryRepository.findBySellerId(1, true).size());

    JsonNode previewJson = objectMapper.readTree(previewResult.getResponse().getContentAsString());
    int batchId = previewJson.get("batchId").asInt();

    // Attempting to explicitly select an invalid row must fail with 400.
    mockMvc
        .perform(
            post("/inventory/import/" + batchId + "/confirm")
                .sessionAttr("account", supplier).header("X-PartSaathi", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"sellerId\":1,\"conflictPolicy\":\"SKIP\",\"selectedRowNumbers\":[1,3]}"))
        .andExpect(status().isBadRequest());
    assertEquals(countBefore, inventoryRepository.findBySellerId(1, true).size());

    // Selecting only valid row #1 commits atomically while leaving invalid/duplicate rows uncommitted.
    mockMvc
        .perform(
            post("/inventory/import/" + batchId + "/confirm")
                .sessionAttr("account", supplier).header("X-PartSaathi", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"sellerId\":1,\"conflictPolicy\":\"SKIP\",\"selectedRowNumbers\":[1]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMMITTED"))
        .andExpect(jsonPath("$.insertedCount").value(1))
        .andExpect(jsonPath("$.failedCount").value(3));

    InventoryItem imported =
        inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, "6305-2RS").orElseThrow();
    assertEquals(5, imported.quantity());
    assertEquals("SKF", imported.manufacturer());
    assertEquals("25mm", imported.specifications().get("bore"));

    // Import history reflects committed batch.
    mockMvc
        .perform(get("/inventory/import/seller/1").sessionAttr("account", supplier))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].batchId").value(batchId))
        .andExpect(jsonPath("$[0].insertedCount").value(1));
  }

  @Test
  void addToQuantityPreservesExistingPriceAndMetadataByDefault() {
    InventoryItem seeded =
        inventoryRepository.save(
            new InventoryItem(
                null,
                4,
                "Repair D",
                "6208-2RS",
                "6208-2RS",
                "OriginalOEM",
                "Original Description",
                PartCategory.BEARING,
                3,
                999.0,
                Map.of("bore", "40mm"),
                true,
                java.time.Instant.now()));

    String csv =
        "Part Number,Manufacturer,Description,Quantity,Price,Category,Specifications\n"
            + "6208-2RS,DifferentBrand,New Desc,7,111.0,MOTOR,bore:99mm\n";

    InventoryImportPreviewResponse preview =
        importService.createPreview(
            4, "add.csv", csv.getBytes(StandardCharsets.UTF_8), null);
    assertEquals("CONFLICT_EXISTING_ACTIVE", preview.rows().get(0).previewStatus());

    InventoryImportCommitResponse committed =
        importService.confirmImport(
            preview.batchId(),
            new ConfirmInventoryImportRequest(
                4, "ADD_TO_QUANTITY", "SKIP", false, List.of(1), List.of()));
    assertEquals(1, committed.updatedCount());

    InventoryItem after = inventoryRepository.findById(seeded.id()).orElseThrow();
    assertEquals(10, after.quantity());
    // Existing price, manufacturer, description, category, specs must remain untouched!
    assertEquals(999.0, after.price());
    assertEquals("OriginalOEM", after.manufacturer());
    assertEquals("Original Description", after.description());
    assertEquals(PartCategory.BEARING, after.category());
    assertEquals("40mm", after.specifications().get("bore"));
  }

  @Test
  void duplicateAndConcurrentConfirmationAreIdempotentAndSafe() throws Exception {
    InventoryItem item =
        inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, "6205-2RS").orElseThrow();
    int initialQty = item.quantity();

    String csv = "Part Number,Quantity\n6205-2RS,4\n";
    InventoryImportPreviewResponse preview =
        importService.createPreview(
            1, "concurrent.csv", csv.getBytes(StandardCharsets.UTF_8), null);

    ConfirmInventoryImportRequest confirmReq =
        new ConfirmInventoryImportRequest(1, "ADD_TO_QUANTITY", "SKIP", false, null, null);

    // Concurrent confirmation from 2 threads simultaneously
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Callable<String>> tasks = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        tasks.add(
            () -> {
              try {
                InventoryImportCommitResponse res =
                    importService.confirmImport(preview.batchId(), confirmReq);
                return "OK:" + res.status() + ":" + res.updatedCount();
              } catch (IllegalStateException ex) {
                return "CONFLICT:" + ex.getMessage();
              }
            });
      }
      List<Future<String>> futures = pool.invokeAll(tasks);
      String r1 = futures.get(0).get();
      String r2 = futures.get(1).get();
      assertTrue(r1.startsWith("OK:COMMITTED") || r2.startsWith("OK:COMMITTED"));
    } finally {
      pool.shutdownNow();
    }

    // Quantity incremented exactly once!
    InventoryItem afterConcurrent =
        inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, "6205-2RS").orElseThrow();
    assertEquals(initialQty + 4, afterConcurrent.quantity());

    // Duplicate retry after COMMITTED is idempotent and does NOT increment again
    InventoryImportCommitResponse retry = importService.confirmImport(preview.batchId(), confirmReq);
    assertEquals("COMMITTED", retry.status());
    InventoryItem afterRetry =
        inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, "6205-2RS").orElseThrow();
    assertEquals(initialQty + 4, afterRetry.quantity());
  }

  @Test
  void midBatchDatabaseFailureDoesNotMarkBatchCommitted() {
    // Failing InventoryRepository wrapper simulating a constraint/DB failure mid-saveAll
    InventoryRepository failingRepo =
        new InventoryRepository() {
          @Override
          public List<SearchStock> searchStock(java.util.Collection<String> exact,
              java.util.Collection<String> alternatives, String category, String brand, String term, int limit) {
            return inventoryRepository.searchStock(exact, alternatives, category, brand, term, limit);
          }

          @Override
          public InventoryItem save(InventoryItem item) {
            return inventoryRepository.save(item);
          }

          @Override
          public List<InventoryItem> saveAll(List<InventoryItem> items) {
            throw new DataIntegrityViolationException("Simulated mid-batch DB failure");
          }

          @Override
          public java.util.Optional<InventoryItem> findById(int id) {
            return inventoryRepository.findById(id);
          }

          @Override
          public java.util.Optional<InventoryItem> findBySellerIdAndNormalizedPartNumber(
              int sellerId, String normalizedPartNumber) {
            return inventoryRepository.findBySellerIdAndNormalizedPartNumber(
                sellerId, normalizedPartNumber);
          }

          @Override
          public List<InventoryItem> findBySellerIdAndNormalizedPartNumbers(
              int sellerId, java.util.Collection<String> normalizedPartNumbers) {
            return inventoryRepository.findBySellerIdAndNormalizedPartNumbers(
                sellerId, normalizedPartNumbers);
          }

          @Override
          public List<InventoryItem> findBySellerId(int sellerId, boolean includeInactive) {
            return inventoryRepository.findBySellerId(sellerId, includeInactive);
          }

          @Override
          public List<InventoryItem> findActiveAvailableByNormalizedPartNumber(
              String normalizedPartNumber) {
            return inventoryRepository.findActiveAvailableByNormalizedPartNumber(
                normalizedPartNumber);
          }

          @Override
          public List<InventoryItem> findAllActiveAvailable() {
            return inventoryRepository.findAllActiveAvailable();
          }

          @Override
          public boolean reserveOneUnit(int inventoryItemId, int sellerId, String normalizedPartNumber) {
            return inventoryRepository.reserveOneUnit(inventoryItemId, sellerId, normalizedPartNumber);
          }
        };

    InventoryImportService failingService =
        new InventoryImportService(
            fileParser,
            headerMapper,
            importRepository,
            failingRepo,
            supplierIdentityResolver,
            partNumberExtractor,
            objectMapper);

    String csv = "Part Number,Quantity\n6405-2RS,8\n";
    InventoryImportPreviewResponse preview =
        failingService.createPreview(
            1, "rollback.csv", csv.getBytes(StandardCharsets.UTF_8), null);

    int beforeCount = inventoryRepository.findBySellerId(1, true).size();
    assertThrows(
        DataIntegrityViolationException.class,
        () ->
            failingService.confirmImport(
                preview.batchId(),
                new ConfirmInventoryImportRequest(1, "SKIP", "SKIP", false, null, null)));

    assertEquals(beforeCount, inventoryRepository.findBySellerId(1, true).size());
    InventoryImportBatch stored = importRepository.findById(preview.batchId()).orElseThrow();
    assertNotEquals(ImportBatchStatus.COMMITTED, stored.status());
  }

  @Test
  void remapBatchUpdatesHeadersWithoutModifyingInventory() throws Exception {
    String csv = "ColX,ColY\n6408-2RS,6\n";
    MockMultipartFile file =
        new MockMultipartFile(
            "file", "custom_headers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

    MvcResult previewRes =
        mockMvc
            .perform(multipart("/inventory/import/preview").file(file).param("sellerId", "1")
                .sessionAttr("account", supplier).header("X-PartSaathi", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.summary.invalidCount").value(1))
            .andReturn();

    int batchId =
        objectMapper.readTree(previewRes.getResponse().getContentAsString()).get("batchId").asInt();

    mockMvc
        .perform(
            post("/inventory/import/" + batchId + "/preview-mapping")
                .sessionAttr("account", supplier).header("X-PartSaathi", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"sellerId\":1,\"columnMapping\":{\"partNumber\":\"ColX\",\"quantity\":\"ColY\"}}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.validNewCount").value(1))
        .andExpect(jsonPath("$.summary.invalidCount").value(0));

    assertTrue(inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, "6408-2RS").isEmpty());
  }

  @Test
  void duplicateFileUploadRequiresExplicitAcknowledgementBeforeReimport() {
    String csv = "Part Number,Quantity\n6410-2RS,5\n";
    byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);

    // First upload & commit
    InventoryImportPreviewResponse firstPreview =
        importService.createPreview(1, "dup_test.csv", bytes, null);
    assertEquals(false, firstPreview.duplicateFileDetected());
    importService.confirmImport(
        firstPreview.batchId(),
        new ConfirmInventoryImportRequest(1, "ADD_TO_QUANTITY", "SKIP", false, null, null));

    // Re-uploading the identical file for the same supplier flags duplicateFileDetected
    InventoryImportPreviewResponse secondPreview =
        importService.createPreview(1, "dup_test_copy.csv", bytes, null);
    assertEquals(true, secondPreview.duplicateFileDetected());
    assertEquals(firstPreview.batchId(), secondPreview.duplicateOfBatchId());
    assertTrue(secondPreview.duplicateFileWarning().contains("Duplicate file detected"));

    // Confirm without acknowledgeDuplicateFile=true must fail with 409 Conflict (IllegalStateException)
    assertThrows(
        IllegalStateException.class,
        () ->
            importService.confirmImport(
                secondPreview.batchId(),
                new ConfirmInventoryImportRequest(
                    1, "ADD_TO_QUANTITY", "SKIP", false, false, null, null)));
    assertEquals(
        5,
        inventoryRepository
            .findBySellerIdAndNormalizedPartNumber(1, "6410-2RS")
            .orElseThrow()
            .quantity());

    // Confirm with explicit acknowledgeDuplicateFile=true succeeds
    InventoryImportCommitResponse acknowledged =
        importService.confirmImport(
            secondPreview.batchId(),
            new ConfirmInventoryImportRequest(
                1, "ADD_TO_QUANTITY", "SKIP", false, true, null, null));
    assertEquals("COMMITTED", acknowledged.status());
    assertEquals(
        10,
        inventoryRepository
            .findBySellerIdAndNormalizedPartNumber(1, "6410-2RS")
            .orElseThrow()
            .quantity());
  }
}
