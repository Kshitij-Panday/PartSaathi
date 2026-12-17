import { useCallback, useEffect, useRef, useState } from "react";
import Button from "../components/common/Button.jsx";
import ConfirmDialog from "../components/common/ConfirmDialog.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import { RefreshIcon } from "../components/common/Icons.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import BulkImportSection from "../components/inventory/BulkImportSection.jsx";
import ImportHistoryPanel from "../components/inventory/ImportHistoryPanel.jsx";
import InventoryCard from "../components/inventory/InventoryCard.jsx";
import InventoryForm from "../components/inventory/InventoryForm.jsx";
import InventoryTable from "../components/inventory/InventoryTable.jsx";
import { IS_JUDGE_MODE } from "../config/appMode.js";
import {
  createInventoryItem,
  deactivateInventoryItem,
  getInventoryImportBatch,
  getInventoryImportHistory,
  getSellerInventory,
  updateInventoryItem,
} from "../services/inventoryApi.js";

import { useAccount } from "../auth/Account.jsx";

function SupplierInventoryWorkspace({
  sellerId,
  sellerLabel,
  includeInactive,
  refreshTick,
  onLoadingChange,
}) {
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [feedback, setFeedback] = useState("");
  const [editingItem, setEditingItem] = useState(null);
  const [pendingDeactivate, setPendingDeactivate] = useState(null);
  const [importBatches, setImportBatches] = useState([]);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [selectedHistoryBatch, setSelectedHistoryBatch] = useState(null);
  const [loadingHistoryDetail, setLoadingHistoryDetail] = useState(false);
  const [resumeBatchId, setResumeBatchId] = useState(null);

  const mountedRef = useRef(true);
  const readSeqRef = useRef(0);
  const includeInactiveRef = useRef(includeInactive);

  const loadImportHistory = useCallback(async (targetSellerId = sellerId) => {
    setLoadingHistory(true);
    try {
      const res = await getInventoryImportHistory(targetSellerId);
      setImportBatches(res.data || []);
    } catch (err) {
      setError((prev) => prev || err?.message || "Failed to load import history.");
    } finally {
      setLoadingHistory(false);
    }
  }, [sellerId]);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    onLoadingChange(loading);
  }, [loading, onLoadingChange]);

  const loadInventory = useCallback(async () => {
    const requestId = ++readSeqRef.current;
    setLoading(true);
    setError("");
    try {
      const res = await getSellerInventory(sellerId, {
        includeInactive: includeInactiveRef.current,
      });
      if (!mountedRef.current || requestId !== readSeqRef.current) return;
      setItems(res.data || []);
    } catch (err) {
      if (!mountedRef.current || requestId !== readSeqRef.current) return;
      setItems([]);
      setError(err?.message || "Failed to load inventory.");
    } finally {
      if (mountedRef.current && requestId === readSeqRef.current) {
        setLoading(false);
      }
    }
  }, [sellerId]);

  useEffect(() => {
    includeInactiveRef.current = includeInactive;
    loadInventory();
  }, [loadInventory, includeInactive, refreshTick]);

  useEffect(() => {
    loadImportHistory(sellerId);
  }, [sellerId, loadImportHistory]);

  async function handleInspectHistoryBatch(batchId) {
    setLoadingHistoryDetail(true);
    setError("");
    try {
      const res = await getInventoryImportBatch(batchId, sellerId);
      setSelectedHistoryBatch(res.data);
    } catch (err) {
      setError(err?.message || "Failed to load import batch details.");
    } finally {
      setLoadingHistoryDetail(false);
    }
  }

  async function handleFormSubmit(formPayload) {
    setSubmitting(true);
    setError("");
    setFeedback("");
    try {
      if (editingItem) {
        const res = await updateInventoryItem(editingItem.id, {
          partNumber: formPayload.partNumber,
          manufacturer: formPayload.manufacturer,
          description: formPayload.description,
          category: formPayload.category,
          quantity: formPayload.quantity,
          price: formPayload.price,
          specifications: formPayload.specifications,
        });
        if (!mountedRef.current) return;
        setEditingItem(null);
        setFeedback(`Updated inventory item #${res.data.id} (${res.data.normalizedPartNumber}).`);
      } else {
        const res = await createInventoryItem(formPayload);
        if (!mountedRef.current) return;
        setFeedback(`Added ${res.data.normalizedPartNumber} (ID #${res.data.id}) to supplier inventory.`);
      }
      await loadInventory();
    } catch (err) {
      if (!mountedRef.current) return;
      setError(err?.message || "Failed to save inventory item.");
    } finally {
      if (mountedRef.current) {
        setSubmitting(false);
      }
    }
  }

  async function handleConfirmDeactivate() {
    if (!pendingDeactivate) return;
    setSubmitting(true);
    setError("");
    setFeedback("");
    try {
      const res = await deactivateInventoryItem(pendingDeactivate.id);
      if (!mountedRef.current) return;
      setPendingDeactivate(null);
      if (editingItem?.id === res.data.id) {
        setEditingItem(null);
      }
      setFeedback(
        `Deactivated ${res.data.normalizedPartNumber} (ID #${res.data.id}). Historical record retained as inactive.`
      );
      await loadInventory();
    } catch (err) {
      if (!mountedRef.current) return;
      setError(err?.message || "Failed to deactivate inventory item.");
    } finally {
      if (mountedRef.current) {
        setSubmitting(false);
      }
    }
  }

  async function handleReactivate(item) {
    setSubmitting(true);
    setError("");
    setFeedback("");
    try {
      const res = await updateInventoryItem(item.id, { active: true });
      if (!mountedRef.current) return;
      setFeedback(`Reactivated ${res.data.normalizedPartNumber} (ID #${res.data.id}).`);
      await loadInventory();
    } catch (err) {
      if (!mountedRef.current) return;
      setError(err?.message || "Failed to reactivate inventory item.");
    } finally {
      if (mountedRef.current) {
        setSubmitting(false);
      }
    }
  }

  return (
    <>
      <InventoryCard items={items} />

      <ErrorMessage message={error} onDismiss={() => setError("")} />

      {feedback && (
        <div className="alert alert-success" role="status">
          <span>{feedback}</span>
        </div>
      )}

      <BulkImportSection
        sellerId={sellerId}
        sellerLabel={sellerLabel}
        resumeBatchId={resumeBatchId}
        onClearResumeBatch={() => setResumeBatchId(null)}
        onHistoryChanged={() => loadImportHistory(sellerId)}
        onImportCompleted={async () => {
          await Promise.all([
            loadInventory(),
            loadImportHistory(sellerId),
          ]);
        }}
      />

      <InventoryForm
        sellerId={sellerId}
        sellerLabel={sellerLabel}
        editingItem={editingItem}
        submitting={submitting}
        onSubmit={handleFormSubmit}
        onCancelEdit={() => setEditingItem(null)}
      />

      <section className="card stack">
        <div className="row-between">
          <div>
            <h2 className="card-title">Supplier Inventory Catalog</h2>
            {!IS_JUDGE_MODE && (
              <p className="card-subtitle">
                Live data from <code className="mono">GET /inventory/seller/{sellerId}</code>
              </p>
            )}
          </div>
          <span className="field-hint tabular">{items.length} item(s)</span>
        </div>

        {loading ? (
          <LoadingSpinner label="Loading supplier inventory..." />
        ) : (
          <InventoryTable
            items={items}
            submitting={submitting}
            onEdit={(item) => {
              setEditingItem(item);
              setFeedback("");
              setError("");
            }}
            onRequestDeactivate={(item) => setPendingDeactivate(item)}
            onReactivate={handleReactivate}
          />
        )}
      </section>

      <ImportHistoryPanel
        sellerId={sellerId}
        batches={importBatches}
        loading={loadingHistory}
        selectedBatch={selectedHistoryBatch}
        loadingDetail={loadingHistoryDetail}
        onRefresh={() => loadImportHistory(sellerId)}
        onInspectBatch={handleInspectHistoryBatch}
        onResumePendingBatch={(batchId) => setResumeBatchId(batchId)}
        onCloseDetail={() => setSelectedHistoryBatch(null)}
      />

      <ConfirmDialog
        open={Boolean(pendingDeactivate)}
        title="Confirm Inventory Deactivation"
        description={
          pendingDeactivate
            ? `Deactivate ${pendingDeactivate.normalizedPartNumber} (ID #${pendingDeactivate.id})? Soft-deleted records remain retained as inactive and are excluded from search and SOS matching.`
            : ""
        }
        confirmLabel="Deactivate Item"
        variant="danger"
        loading={submitting}
        onConfirm={handleConfirmDeactivate}
        onCancel={() => setPendingDeactivate(null)}
      />
    </>
  );
}

export default function InventoryPage({ onNavigate }) {
  const { sellerId, username } = useAccount();
  const [includeInactive, setIncludeInactive] = useState(false);
  const [loading, setLoading] = useState(false);
  const [refreshTick, setRefreshTick] = useState(0);

  const label = username + " · Supplier #" + sellerId;
  return (
    <div className="stack">
      <section className="card row-between">
        <div className="row">
          <strong>{label}</strong>
          <label
            className="row"
            style={{ gap: "6px", fontSize: "13px", marginTop: "22px", cursor: "pointer" }}
          >
            <input
              type="checkbox"
              checked={includeInactive}
              onChange={(e) => setIncludeInactive(e.target.checked)}
            />
            <span>Include inactive items</span>
          </label>
        </div>

        <div className="row" style={{ marginTop: "18px" }}>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => onNavigate("inventory-search")}
          >
            Open Part &amp; Alternative Search
          </Button>
          <Button
            variant="primary"
            size="sm"
            loading={loading}
            onClick={() => setRefreshTick((t) => t + 1)}
          >
            <RefreshIcon size={15} />
            Refresh
          </Button>
        </div>
      </section>

      <SupplierInventoryWorkspace
        key={sellerId}
        sellerId={sellerId}
        sellerLabel={username}
        includeInactive={includeInactive}
        refreshTick={refreshTick}
        onLoadingChange={setLoading}
      />
    </div>
  );
}
