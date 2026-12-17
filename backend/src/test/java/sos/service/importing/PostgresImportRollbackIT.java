package sos.service.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import sos.dto.request.ConfirmInventoryImportRequest;
import sos.dto.response.InventoryImportPreviewResponse;
import sos.model.ImportBatchStatus;
import sos.model.InventoryImportBatch;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.repository.InventoryImportRepository;
import sos.repository.InventoryRepository;

/**
 * Verifies real PostgreSQL @Transactional rollback when a mid-batch failure occurs after
 * an inventory write has been flushed inside the active transaction.
 *
 * <p>Run manually against PostgreSQL 18 with:
 * {@code mvn test -Dtest=PostgresImportRollbackIT -Dverify.pg.rollback=true}
 */
@SpringBootTest
@EnabledIfSystemProperty(named = "verify.pg.rollback", matches = "true")
class PostgresImportRollbackIT {

  @Autowired private InventoryImportService importService;
  @Autowired private InventoryImportRepository importRepository;
  @MockitoSpyBean private InventoryRepository inventoryRepository;

  @Test
  void midBatchFailureRollsBackFlushedInventoryAndBatchStatusInPostgres() {
    String uniquePart1 = "RB-PART-" + System.currentTimeMillis() + "-A";
    String uniquePart2 = "RB-PART-" + System.currentTimeMillis() + "-B";
    String csv =
        "Part Number,Quantity,Price\n"
            + uniquePart1
            + ",5,100\n"
            + uniquePart2
            + ",8,200\n";

    InventoryImportPreviewResponse preview =
        importService.createPreview(
            1, "pg_rollback_test.csv", csv.getBytes(StandardCharsets.UTF_8), null);

    try {
      int initialSellerCount = inventoryRepository.findBySellerId(1, true).size();

      doAnswer(
              invocation -> {
                @SuppressWarnings("unchecked")
                List<InventoryItem> batch = (List<InventoryItem>) invocation.getArgument(0);
                // Persist and flush first row to PostgreSQL, then fail mid-batch before commit.
                inventoryRepository.save(
                    new InventoryItem(
                        null,
                        batch.get(0).sellerId(),
                        batch.get(0).sellerName(),
                        batch.get(0).partNumber(),
                        batch.get(0).normalizedPartNumber(),
                        batch.get(0).manufacturer(),
                        batch.get(0).description(),
                        PartCategory.OTHER,
                        batch.get(0).quantity(),
                        batch.get(0).price(),
                        batch.get(0).specifications(),
                        true,
                        Instant.now()));
                throw new DataIntegrityViolationException("Simulated mid-batch PostgreSQL failure");
              })
          .when(inventoryRepository)
          .saveAll(anyList());

      assertThrows(
          DataIntegrityViolationException.class,
          () ->
              importService.confirmImport(
                  preview.batchId(),
                  new ConfirmInventoryImportRequest(1, "SKIP", "SKIP", false, null, null)));

      assertEquals(initialSellerCount, inventoryRepository.findBySellerId(1, true).size());
      assertTrue(
          inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, uniquePart1).isEmpty());
      assertTrue(
          inventoryRepository.findBySellerIdAndNormalizedPartNumber(1, uniquePart2).isEmpty());

      InventoryImportBatch afterRollback =
          importRepository.findById(preview.batchId()).orElseThrow();
      assertEquals(ImportBatchStatus.PENDING_CONFIRMATION, afterRollback.status());
    } finally {
      importService.cancelBatch(preview.batchId(), 1);
    }
  }
}
