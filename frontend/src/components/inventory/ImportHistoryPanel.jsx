import Button from "../common/Button.jsx";
import EmptyState from "../common/EmptyState.jsx";
import { FileTextIcon, RefreshIcon } from "../common/Icons.jsx";
import LoadingSpinner from "../common/LoadingSpinner.jsx";
import StatusBadge from "../common/StatusBadge.jsx";
import { IS_JUDGE_MODE } from "../../config/appMode.js";
import { downloadImportRowReport } from "../../utils/csvExport.js";
import ImportPreviewTable from "./ImportPreviewTable.jsx";

const BATCH_STATUS_VARIANT = {
  COMMITTED: "yes",
  PENDING_CONFIRMATION: "demo",
  COMMITTING: "info",
  CANCELLED: "no",
  FAILED: "error",
};

function formatDateTime(iso) {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString();
}

export default function ImportHistoryPanel({
  sellerId,
  batches = [],
  loading = false,
  selectedBatch = null,
  loadingDetail = false,
  onRefresh,
  onInspectBatch,
  onResumePendingBatch,
  onCloseDetail,
}) {
  return (
    <section className="card stack">
      <div className="row-between">
        <div>
          <h2 className="card-title">Import History &amp; Traceability</h2>
          <p className="card-subtitle">
            {IS_JUDGE_MODE
              ? "Review spreadsheet and paper register batches and inspect row-level outcomes."
              : `Audit trail from GET /inventory/import/seller/${sellerId}`}
          </p>
        </div>
        <Button size="sm" variant="secondary" loading={loading} onClick={onRefresh}>
          <RefreshIcon size={15} />
          Refresh History
        </Button>
      </div>

      {loading ? (
        <LoadingSpinner label="Loading import history..." />
      ) : !batches.length ? (
        <EmptyState
          icon={<FileTextIcon size={22} />}
          title="No bulk import batches yet"
          description="Upload a CSV or Excel (.xlsx) spreadsheet above to stage and confirm an inventory import."
        />
      ) : (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th>Batch ID</th>
                <th>Filename &amp; Type</th>
                <th>Import Date</th>
                <th>Rows</th>
                <th>Inserted / Updated</th>
                <th>Skipped / Failed</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {batches.map((b) => (
                <tr key={b.batchId}>
                  <td className="tabular">
                    <strong>#{b.batchId}</strong>
                  </td>
                  <td>
                    <div className="stack" style={{ gap: "2px" }}>
                      <span>{b.fileName}</span>
                      <span className="field-hint">
                        <span className="badge badge-neutral" style={{ fontSize: "11px" }}>
                          {b.fileType}
                        </span>{" "}
                        {b.fileSha256 && (
                          <code className="mono">SHA-256: {b.fileSha256.slice(0, 10)}…</code>
                        )}
                      </span>
                    </div>
                  </td>
                  <td className="field-hint" style={{ whiteSpace: "nowrap" }}>
                    <div>Created: {formatDateTime(b.createdAt)}</div>
                    {b.confirmedAt && <div>Confirmed: {formatDateTime(b.confirmedAt)}</div>}
                  </td>
                  <td className="tabular">{b.totalRows}</td>
                  <td className="tabular">
                    +{b.insertedCount} / {b.updatedCount} updated
                  </td>
                  <td className="tabular">
                    {b.skippedCount} skipped / {b.failedCount} failed
                  </td>
                  <td>
                    <StatusBadge variant={BATCH_STATUS_VARIANT[b.status] || "neutral"}>
                      {b.status}
                    </StatusBadge>
                  </td>
                  <td>
                    <div className="row" style={{ gap: "6px" }}>
                      <Button
                        size="sm"
                        variant="secondary"
                        disabled={loadingDetail}
                        onClick={() => onInspectBatch(b.batchId)}
                      >
                        View Details
                      </Button>
                      {b.status === "PENDING_CONFIRMATION" && onResumePendingBatch && (
                        <Button
                          size="sm"
                          variant="primary"
                          disabled={loadingDetail}
                          onClick={() => onResumePendingBatch(b.batchId)}
                        >
                          Resume
                        </Button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {loadingDetail && <LoadingSpinner label="Loading batch row details..." />}

      {selectedBatch && !loadingDetail && (
        <div className="import-subpanel stack">
          <div className="row-between">
            <div>
              <h3 className="import-subpanel-title">
                Batch #{selectedBatch.batchId} Row Outcomes — {selectedBatch.fileName}
              </h3>
              <p className="field-hint">
                Status: {selectedBatch.status} · Total rows: {selectedBatch.summary?.totalRows ?? 0} · Inserted:{" "}
                {selectedBatch.summary?.insertedCount ?? 0} · Updated:{" "}
                {selectedBatch.summary?.updatedCount ?? 0} · Skipped:{" "}
                {selectedBatch.summary?.skippedCount ?? 0} · Failed:{" "}
                {selectedBatch.summary?.failedCount ?? 0}
              </p>
            </div>
            <div className="row" style={{ gap: "8px" }}>
              <Button
                size="sm"
                variant="secondary"
                onClick={() => downloadImportRowReport(selectedBatch)}
              >
                Download CSV Report
              </Button>
              <Button size="sm" variant="ghost" onClick={onCloseDetail}>
                Close
              </Button>
            </div>
          </div>

          <ImportPreviewTable rows={selectedBatch.rows || []} isPending={false} />
        </div>
      )}
    </section>
  );
}
