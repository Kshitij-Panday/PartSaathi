import { Suspense, lazy, useEffect, useState } from "react";
import AppLayout from "./components/layout/AppLayout.jsx";
import LoadingSpinner from "./components/common/LoadingSpinner.jsx";
import { useSos } from "./hooks/useSos.js";
import ActiveRequest from "./pages/ActiveRequest.jsx";
import ApiTesting from "./pages/ApiTesting.jsx";
import Dashboard from "./pages/Dashboard.jsx";
import NewSos from "./pages/NewSos.jsx";
import SellerConsolePage from "./pages/SellerConsolePage.jsx";

const OcrSpike = lazy(() => import("./pages/OcrSpike.jsx"));

const PAGE_META = {
  dashboard: {
    title: "Overview Dashboard",
    subtitle: "PartSaathi · Industrial Spare Parts Discovery & Emergency Procurement",
  },
  "new-sos": {
    title: "Raise Emergency SOS",
    subtitle: "Broadcast a stopped-line spare part request to nearby sellers",
  },
  active: {
    title: "Active SOS Workspace",
    subtitle: "Live seller waves, rescue routes, quotes, and offer acceptance",
  },
  "seller-console": {
    title: "Demo Seller Console",
    subtitle: "Development & demo interface for submitting seller Yes/No responses",
  },
  "api-testing": {
    title: "API Testing",
    subtitle: "Inspect live Spring Boot endpoints, HTTP status codes, and JSON payloads",
  },
  "ocr-spike": {
    title: "PaddleOCR Spike (Isolated)",
    subtitle: "Feasibility test page — not connected to SOS workflow",
  },
};

function readPageFromHash() {
  const hash = window.location.hash.replace(/^#/, "");
  return PAGE_META[hash] ? hash : "dashboard";
}

export default function App() {
  const [currentPage, setCurrentPage] = useState(readPageFromHash);
  const [createdNotice, setCreatedNotice] = useState(null);

  const sos = useSos();

  useEffect(() => {
    const onHashChange = () => setCurrentPage(readPageFromHash());
    window.addEventListener("hashchange", onHashChange);
    return () => window.removeEventListener("hashchange", onHashChange);
  }, []);

  function navigate(page) {
    if (!PAGE_META[page]) return;
    sos.clearError();
    setCurrentPage(page);
    if (window.location.hash !== `#${page}`) {
      window.location.hash = page;
    }
  }

  function handleSosCreated(created) {
    setCreatedNotice({ id: created.id, part: created.part });
    navigate("active");
  }

  async function handleSelectSessionRequest(id) {
    try {
      await sos.refreshRequest(id);
      navigate("active");
    } catch {
      navigate("active");
    }
  }

  const meta = PAGE_META[currentPage];

  return (
    <AppLayout
      currentPage={currentPage}
      pageTitle={meta.title}
      pageSubtitle={meta.subtitle}
      onNavigate={navigate}
      activeRequest={sos.activeRequest}
      apiConnected={sos.apiConnected}
    >
      {currentPage === "dashboard" && (
        <Dashboard
          activeRequest={sos.activeRequest}
          sessionRequests={sos.sessionRequests}
          onNavigate={navigate}
          onSelectSessionRequest={handleSelectSessionRequest}
        />
      )}

      {currentPage === "new-sos" && (
        <NewSos
          submitting={sos.submitting}
          error={sos.error}
          onClearError={sos.clearError}
          onCreateSos={sos.createSos}
          onCreated={handleSosCreated}
        />
      )}

      {currentPage === "active" && (
        <ActiveRequest
          activeRequest={sos.activeRequest}
          loading={sos.loading}
          submitting={sos.submitting}
          error={sos.error}
          autoPolling={sos.autoPolling}
          createdNotice={createdNotice}
          onDismissCreatedNotice={() => setCreatedNotice(null)}
          onToggleAutoPolling={sos.setAutoPolling}
          onClearError={sos.clearError}
          onRefresh={sos.refreshRequest}
          onAcceptOffer={sos.acceptOffer}
          onNavigate={navigate}
        />
      )}

      {currentPage === "seller-console" && (
        <SellerConsolePage
          activeRequest={sos.activeRequest}
          sessionRequests={sos.sessionRequests}
          loading={sos.loading}
          submitting={sos.submitting}
          error={sos.error}
          onClearError={sos.clearError}
          onLoadRequest={sos.loadRequestIntoConsole}
          onSubmitReply={sos.submitReply}
        />
      )}

      {currentPage === "api-testing" && (
        <ApiTesting
          activeRequest={sos.activeRequest}
          apiConnected={sos.apiConnected}
          lastOperation={sos.lastOperation}
          submitting={sos.submitting}
          loading={sos.loading}
          error={sos.error}
          onClearError={sos.clearError}
          onCreateSos={sos.createSos}
          onGetStatus={sos.refreshRequest}
          onSubmitReply={sos.submitReply}
          onAcceptOffer={sos.acceptOffer}
        />
      )}

      {currentPage === "ocr-spike" && (
        <Suspense
          fallback={
            <div className="card">
              <LoadingSpinner label="Loading isolated PaddleOCR test page..." />
            </div>
          }
        >
          <OcrSpike />
        </Suspense>
      )}
    </AppLayout>
  );
}
