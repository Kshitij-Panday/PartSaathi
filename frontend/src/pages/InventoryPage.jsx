import { useCallback, useEffect, useState } from "react";
import Button from "../components/common/Button.jsx";
import ConfirmDialog from "../components/common/ConfirmDialog.jsx";
import ErrorMessage from "../components/common/ErrorMessage.jsx";
import { AlertIcon, RefreshIcon } from "../components/common/Icons.jsx";
import LoadingSpinner from "../components/common/LoadingSpinner.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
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

const SUPPLIERS = [
  { id: 1, label: "Factory A (Supplier #1 · factory · 2 km)" },
  { id: 2, label: "Dealer B (Supplier #2 · dealer · 4 km)" },
  { id: 3, label: "Factory C (Supplier #3 · factory · 1 km)" },
  { id: 4, label: "Repair D (Supplier #4 · repair · 3 km)" },
  { id: 5, label: "Factory E (Supplier #5 · factory · 6 km)" },
];

export default function InventoryPage({ onNavigate }) {
  const [sellerId, setSellerId] = useState(1);
  const [includeInactive, setIncludeInactive] = useState(false);
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(false);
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

  const selectedSeller = SUPPLIERS.find((s) => s.id === sellerId) || SUPPLIERS[0];

  const loadInventory = useCallback(
    async (targetSellerId = sellerId, showInactive = includeInactive) => {
      setLoading(true);
      setError("");
      try {
        const res = await getSellerInventory(targetSellerId, {
          includeInactive: showInactive,
        });
        setItems(res.data || []);
      } catch (err) {
        setError(err?.message || "Failed to load inventory.");
      } finally {
        setLoading(false);
      }
    },
    [sellerId, includeInactive]
  );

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
    loadInventory(sellerId, includeInactive);
  }, [sellerId, includeInactive, loadInventory]);

  useEffect(() => {
    loadImportHistory(sellerId);
  }, [sellerId, loadImportHistory]);

  function handleSellerChange(nextId) {
    setSellerId(Number(nextId));
    setEditingItem(null);
    setSelectedHistoryBatch(null);
    setResumeBatchId(null);
    setFeedback("");
  }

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
        setEditingItem(null);
        setFeedback(`Updated inventory item #${res.data.id} (${res.data.normalizedPartNumber}).`);
      } else {
        const res = await createInventoryItem(formPayload);
        setFeedback(`Added ${res.data.normalizedPartNumber} (ID #${res.data.id}) to supplier inventory.`);
      }
      await loadInventory(sellerId, includeInactive);
    } catch (err) {
      setError(err?.message || "Failed to save inventory item.");
    } finally {
      setSubmitting(false);
    }
  }

  async function handleConfirmDeactivate() {
    if (!pendingDeactivate) return;
    setSubmitting(true);
    setError("");
    setFeedback("");
    try {
      const res = await deactivateInventoryItem(pendingDeactivate.id);
      setPendingDeactivate(null);
      if (editingItem?.id === res.data.id) {
        setEditingItem(null);
      }
      setFeedback(
        `Deactivated ${res.data.normalizedPartNumber} (ID #${res.data.id}). Historical record retained as inactive.`
      );
      await loadInventory(sellerId, includeInactive);
    } catch (err) {
      setError(err?.message || "Failed to deactivate inventory item.");
    } finally {
      setSubmitting(false);
    }
  }

  async function handleReactivate(item) {
    setSubmitting(true);
    setError("");
    setFeedback("");
    try {
      const res = await updateInventoryItem(item.id, { active: true });
      setFeedback(`Reactivated ${res.data.normalizedPartNumber} (ID #${res.data.id}).`);
      await loadInventory(sellerId, includeInactive);
    } catch (err) {
      setError(err?.message || "Failed to reactivate inventory item.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="stack">
      {!IS_JUDGE_MODE && (
        <div className="alert alert-warning">
          <div className="row" style={{ gap: "10px" }}>
            <AlertIcon size={18} />
            <div>
              <div className="row" style={{ gap: "8px", marginBottom: "2px" }}>
                <strong>SUPPLIER INVENTORY WORKSPACE</strong>
                <StatusBadge variant="demo">Demo / Development Only</StatusBadge>
              </div>
              <span>
                Supplier authentication is not implemented. Select a supplier below to manage persistent PostgreSQL inventory records.
              </span>
            </div>
          </div>
        </div>
      )}

      <section className="card row-between">
        <div className="row" style={{ gap: "12px", flex: 1 }}>
          <div className="field" style={{ minWidth: "280px", flex: 1, maxWidth: "420px" }}>
            <label className="field-label" htmlFor="demo-seller-select">
              Select Supplier
            </label>
            <select
              id="demo-seller-select"
              className="select"
              value={sellerId}
              onChange={(e) => handleSellerChange(e.target.value)}
            >
              {SUPPLIERS.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.label}
                </option>
              ))}
            </select>
          </div>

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
            onClick={() => loadInventory(sellerId, includeInactive)}
          >
            <RefreshIcon size={15} />
            Refresh
          </Button>
        </div>
      </section>

      <InventoryCard items={items} />

      <ErrorMessage message={error} onDismiss={() => setError("")} />

      {feedback && (
        <div className="alert alert-success" role="status">
          <span>{feedback}</span>
        </div>
      )}

      <BulkImportSection
        sellerId={sellerId}
        sellerLabel={selectedSeller.label}
        resumeBatchId={resumeBatchId}
        onClearResumeBatch={() => setResumeBatchId(null)}
        onHistoryChanged={() => loadImportHistory(sellerId)}
        onImportCompleted={async () => {
          await Promise.all([
            loadInventory(sellerId, includeInactive),
            loadImportHistory(sellerId),
          ]);
        }}
      />

      <InventoryForm
        sellerId={sellerId}
        sellerLabel={selectedSeller.label}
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
    </div>
  );
}
