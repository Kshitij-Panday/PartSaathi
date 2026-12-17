import { useEffect, useState } from "react";
import { apiRequest } from "../services/apiClient.js";
import Button from "../components/common/Button.jsx";
import StatusBadge from "../components/common/StatusBadge.jsx";
import { RefreshIcon } from "../components/common/Icons.jsx";
import "./feed.css";

const states = {
  inbox: ["Needs reply", "Quoted", "Declined", "Accepted", "Closed"],
  history: ["Waiting", "Quotes received", "Accepted"],
};
const variant = {
  "Needs reply": "active", "Quotes received": "info", Accepted: "accepted",
  Quoted: "info", Waiting: "active", Declined: "neutral", Closed: "neutral",
};
const money = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", minimumFractionDigits: 0 });
const date = new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" });

export default function RequestFeed({ page, onOpen, onNavigate }) {
  const inbox = page === "inbox";
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState("");
  const [cursors, setCursors] = useState([]);
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(true);
  const [opening, setOpening] = useState(null);
  const [failure, setFailure] = useState("");
  const [openError, setOpenError] = useState("");
  const [revision, setRevision] = useState(0);
  const params = new URLSearchParams({ q: query.trim(), status });
  if (cursors.length) params.set("before", cursors.at(-1));
  const path = "/sos/" + page + "?" + params;
  const data = result?.path === path ? result : null;

  useEffect(() => {
    let disposed = false;
    let timer;
    async function read() {
      if (!document.hidden) {
        setBusy(true);
        try {
          const { data } = await apiRequest(path);
          if (!disposed) {
            setResult({ ...data, path, time: new Date() });
            setFailure("");
          }
        } catch (err) {
          if (!disposed) setFailure(err.message);
        } finally {
          if (!disposed) setBusy(false);
        }
      }
      if (!disposed) timer = setTimeout(read, 10000);
    }
    setBusy(true);
    setFailure("");
    setOpenError("");
    timer = setTimeout(read, 200);
    return () => { disposed = true; clearTimeout(timer); };
  }, [path, revision]);

  async function open(id) {
    setOpening(id);
    setOpenError("");
    try { await onOpen(id); }
    catch (err) { setOpenError(err.message); }
    finally { setOpening(null); }
  }

  return (
    <section className="card stack request-feed" aria-label={inbox ? "Supplier inbox" : "Request history"}>
      <div className="row-between">
        <div>
          <h2 className="card-title">{inbox ? "Matched requests" : "Your requests"}</h2>
          <p className="card-subtitle">
            {inbox ? "Requests appear when your wave opens." : "Open a request to compare quotes or review an acceptance."}
            {" "}Newest first · Refreshes every 10 seconds
          </p>
        </div>
        <Button variant="secondary" size="sm" disabled={busy} onClick={() => setRevision(v => v + 1)}>
          <RefreshIcon size={15} /> Refresh
        </Button>
      </div>
      <div className="feed-tools">
        <input className="input" type="search" aria-label="Search requests" maxLength={120}
          placeholder="Search by part or SOS number" value={query}
          onChange={e => { setQuery(e.target.value); setCursors([]); }} />
        <select className="select" aria-label="Request status" value={status}
          onChange={e => { setStatus(e.target.value); setCursors([]); }}>
          <option value="">All statuses</option>
          {states[page].map(s => <option key={s}>{s}</option>)}
        </select>
      </div>
      {(failure || openError) && <p role="alert" className="alert alert-error">
        {openError || failure} {failure && data && "Showing the last successful update."}
      </p>}
      {!data && !failure && <p role="status">Loading requests…</p>}
      {data && !data.items.length && <div className="feed-empty">
        {query || status || cursors.length ? <>
          <h3>No matching requests</h3>
          <Button variant="secondary" onClick={() => { setQuery(""); setStatus(""); setCursors([]); }}>Reset filters</Button>
        </> : <>
          <h3>{inbox ? "No requests yet" : "No SOS requests yet"}</h3>
          <p>{inbox ? "Keep stock up to date so buyers can find your parts." : "Your first SOS will appear here."}</p>
          <Button onClick={() => onNavigate(inbox ? "inventory" : "new-sos")}>
            {inbox ? "Manage inventory" : "Raise an SOS"}
          </Button>
        </>}
      </div>}
      {data?.items.map(item => (
        <article className="feed-line" key={item.id}>
          <div className="feed-part">
            <strong>{item.part}</strong>
            <span>SOS #{item.id} · <time dateTime={item.createdAt}>{date.format(new Date(item.createdAt))}</time></span>
          </div>
          <StatusBadge variant={variant[item.status]}>{item.status}</StatusBadge>
          <div className="feed-price">
            {item.price != null && <>
              <span>{inbox ? "Your quote" : item.status === "Accepted" ? "Accepted price" : "Lowest quote"}</span>
              <strong>{money.format(item.price)}</strong>
            </>}
          </div>
          <Button size="sm" disabled={opening !== null} loading={opening === item.id}
            aria-label={"Open SOS " + item.id} onClick={() => open(item.id)}
            variant={item.status === "Needs reply" ? "primary" : "secondary"}>
            {item.status === "Needs reply" ? "Reply" : "Open"}
          </Button>
        </article>
      ))}
      {data && <div className="row-between feed-footer">
        <span>Updated {data.time.toLocaleTimeString()} · Page {cursors.length + 1}</span>
        <div className="row">
          {cursors.length > 0 && <Button variant="secondary" size="sm" onClick={() => setCursors(c => c.slice(0, -1))}>Newer</Button>}
          {data.next && <Button variant="secondary" size="sm" onClick={() => setCursors(c => [...c, data.next])}>Older</Button>}
        </div>
      </div>}
    </section>
  );
}
