import { useState } from "react";
import Sidebar from "./Sidebar.jsx";
import Topbar from "./Topbar.jsx";

export default function AppLayout({
  currentPage,
  pageTitle,
  pageSubtitle,
  onNavigate,
  activeRequest,
  apiConnected,
  children,
}) {
  const [mobileOpen, setMobileOpen] = useState(false);

  return (
    <div className="app-shell">
      <Sidebar
        currentPage={currentPage}
        onNavigate={onNavigate}
        activeRequest={activeRequest}
        apiConnected={apiConnected}
        mobileOpen={mobileOpen}
        onCloseMobile={() => setMobileOpen(false)}
      />
      <div className="app-main">
        <Topbar
          title={pageTitle}
          subtitle={pageSubtitle}
          activeRequest={activeRequest}
          onOpenMobile={() => setMobileOpen(true)}
          onNavigate={onNavigate}
          currentPage={currentPage}
        />
        <main className="workspace-content">{children}</main>
      </div>
    </div>
  );
}
