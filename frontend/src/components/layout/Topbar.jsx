import { IS_JUDGE_MODE } from "../../config/appMode.js";
import { API_BASE_URL } from "../../services/apiClient.js";
import Button from "../common/Button.jsx";
import { MenuIcon, SosBoltIcon } from "../common/Icons.jsx";
import StatusBadge from "../common/StatusBadge.jsx";

import { useAccount } from "../../auth/Account.jsx";

export default function Topbar({
  title,
  subtitle,
  activeRequest,
  onOpenMobile,
  onNavigate,
  currentPage,
}) {
  const { role } = useAccount();
  return (
    <header className="topbar">
      <div className="topbar-left">
        <button
          type="button"
          className="mobile-menu-btn"
          onClick={onOpenMobile}
          aria-label="Open navigation menu"
        >
          <MenuIcon size={20} />
        </button>
        <div style={{ minWidth: 0 }}>
          <h1 className="topbar-title">{title}</h1>
          {subtitle && <div className="topbar-subtitle">{subtitle}</div>}
        </div>
      </div>

      <div className="topbar-right">
        {!IS_JUDGE_MODE && API_BASE_URL && (
          <span className="api-pill mono" title="Configured backend API base URL">
            {API_BASE_URL}
          </span>
        )}

        {role === "buyer" && activeRequest && (
          <button
            type="button"
            onClick={() => onNavigate("active")}
            style={{ background: "none", border: 0, padding: 0 }}
            title="Jump to Active SOS Workspace"
          >
            <StatusBadge variant={activeRequest.accepted != null ? "accepted" : "active"}>
              SOS #{activeRequest.id}: {activeRequest.accepted != null ? "Accepted" : "Active"}
            </StatusBadge>
          </button>
        )}

        {role === "buyer" && currentPage !== "new-sos" && (
          <Button variant="sos" size="sm" onClick={() => onNavigate("new-sos")}>
            <SosBoltIcon size={15} />
            Raise SOS
          </Button>
        )}
      </div>
    </header>
  );
}
