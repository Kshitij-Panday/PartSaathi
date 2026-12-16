import { IS_JUDGE_MODE } from "../../config/appMode.js";
import {
  ActivityIcon,
  BrandIcon,
  CloseIcon,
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
  { id: "inventory", label: "Supplier Inventory Workspace", icon: PackageIcon },
  { id: "inventory-search", label: "Part & Alternative Search", icon: SearchIcon },
  { id: "seller-console", label: "Supplier Response Workspace", icon: StoreIcon },
];

const NAV_ITEMS = IS_JUDGE_MODE
  ? BASE_NAV_ITEMS
  : [...BASE_NAV_ITEMS, { id: "api-testing", label: "API Testing", icon: TerminalIcon }];

export default function Sidebar({
  currentPage,
  onNavigate,
  activeRequest,
  apiConnected,
  mobileOpen,
  onCloseMobile,
}) {
  const connLabel =
    apiConnected === true
      ? "API Verified"
      : apiConnected === false
        ? "Backend Unreachable"
        : "Not Yet Tested";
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
          <div className="nav-section-label">Operations</div>
          {NAV_ITEMS.map((item) => {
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
          {IS_JUDGE_MODE ? (
            <div className="sidebar-meta-row" style={{ fontSize: "11px" }}>
              <span>Evaluation Environment</span>
              <span>Sample Data</span>
            </div>
          ) : (
            <>
              <div className="sidebar-meta-row">
                <span>
                  <span className={`conn-dot ${connClass}`} />
                  {connLabel}
                </span>
              </div>
              <div className="sidebar-meta-row" style={{ fontSize: "11px" }}>
                <span>Storage</span>
                <span>PostgreSQL / JPA</span>
              </div>
            </>
          )}
        </div>
      </aside>
    </>
  );
}
