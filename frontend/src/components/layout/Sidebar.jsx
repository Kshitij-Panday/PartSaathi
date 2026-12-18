import { useAccount } from "../../auth/Account.jsx";
import {
  ActivityIcon,
  BrandIcon,
  CloseIcon,
  ClockIcon,
  DashboardIcon,
  PackageIcon,
  SearchIcon,
  SosBoltIcon,
  StoreIcon,
  TerminalIcon,
} from "../common/Icons.jsx";

const BASE_NAV_ITEMS = [
  { id: "new-sos", label: "Raise Emergency SOS", icon: SosBoltIcon, sos: true },
  { id: "dashboard", label: "Overview Dashboard", icon: DashboardIcon },
  { id: "active", label: "Active SOS Workspace", icon: ActivityIcon },
  { id: "history", label: "Request history", icon: ClockIcon },
  { id: "inbox", label: "Supplier inbox", icon: ActivityIcon },
  { id: "inventory", label: "Supplier Inventory Workspace", icon: PackageIcon },
  { id: "inventory-search", label: "Part & Alternative Search", icon: SearchIcon },
  { id: "api-testing", label: "API Testing", icon: TerminalIcon },
  { id: "seller-console", label: "Supplier Response Workspace", icon: StoreIcon },
];

export default function Sidebar({
  currentPage,
  onNavigate,
  activeRequest,
  apiConnected,
  mobileOpen,
  onCloseMobile,
}) {
  const { username, role, pages, logout, error, workspaces, switchWorkspace } = useAccount();
  const connLabel =
    apiConnected === true
      ? "API Verified"
      : apiConnected === false
        ? "Backend Unreachable"
        : "Signed in";
  const connClass = apiConnected === true ? "ok" : apiConnected === false ? "err" : "idle";

  return (
    <>
      <div
        className={`sidebar-backdrop ${mobileOpen ? "open" : ""}`}
        onClick={onCloseMobile}
        aria-hidden="true"
      />
      <aside className={`sidebar ${mobileOpen ? "open" : ""}`} aria-label="Primary Navigation">
        <div className="sidebar-header">
          <div className="brand">
            <span className="brand-mark">
              <BrandIcon size={20} />
            </span>
            <div>
              <div className="brand-name">PartSaathi</div>
              <div className="brand-subtitle">Emergency Parts Network</div>
            </div>
          </div>
          <button
            type="button"
            className="sidebar-close"
            onClick={onCloseMobile}
            aria-label="Close navigation menu"
          >
            <CloseIcon size={18} />
          </button>
        </div>

        <nav className="sidebar-nav">
          {workspaces?.length > 1 && (
            <div className="workspace-switch" role="group" aria-label="Workspace">
              {workspaces.map(name => (
                <button type="button" key={name} aria-pressed={name === role}
                  onClick={() => { switchWorkspace(name); onCloseMobile(); }}>
                  {name === "buyer" ? "Buyer" : "Supplier"}
                </button>
              ))}
            </div>
          )}
          <div className="nav-section-label">Operations</div>
          {BASE_NAV_ITEMS.filter(item => pages.includes(item.id)).map((item) => {
            const IconComp = item.icon;
            const isActive = currentPage === item.id;
            return (
              <button
                key={item.id}
                type="button"
                className={`nav-item ${item.sos ? "nav-item-sos" : ""} ${isActive ? "active" : ""}`}
                onClick={() => {
                  onNavigate(item.id);
                  onCloseMobile();
                }}
              >
                <IconComp size={17} />
                <span>{item.label}</span>
                {item.id === "active" && activeRequest && (
                  <span className="nav-pill tabular">#{activeRequest.id}</span>
                )}
              </button>
            );
          })}
        </nav>

        <div className="sidebar-footer">
          <div className="sidebar-meta-row"><span className={`conn-dot ${connClass}`} />{connLabel}</div>
          <div className="sidebar-meta-row" style={{ overflowWrap: "anywhere" }}>@{username} · {role}</div>
          {error && <span role="alert">{error}</span>}
          <button type="button" className="btn btn-secondary btn-sm" onClick={logout}>Sign out</button>
        </div>
      </aside>
    </>
  );
}
