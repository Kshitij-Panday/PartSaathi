import { useEffect, useState } from "react";
import AppLayout from "./components/layout/AppLayout.jsx";
import { IS_JUDGE_MODE } from "./config/appMode.js";
import { useSos } from "./hooks/useSos.js";
import ActiveRequest from "./pages/ActiveRequest.jsx";
import ApiTesting from "./pages/ApiTesting.jsx";
import Dashboard from "./pages/Dashboard.jsx";
import InventoryPage from "./pages/InventoryPage.jsx";
import InventorySearchPage from "./pages/InventorySearchPage.jsx";
import NewSos from "./pages/NewSos.jsx";
import SellerConsolePage from "./pages/SellerConsolePage.jsx";

const BASE_PAGE_META = {
  dashboard: {
    title: "Overview Dashboard",
    subtitle: "PartSaathi · Industrial Spare Parts Discovery & Emergency Procurement",
  },
  "new-sos": {
    title: "Raise Emergency SOS",
    subtitle: "Broadcast a stopped-line spare part request to nearby suppliers",
  },
  active: {
    title: "Active SOS Workspace",
    subtitle: "Live supplier waves, matching routes, quotes, and offer acceptance",
  },
  inventory: {
    title: "Supplier Inventory Workspace",
    subtitle: "Manage spare-part availability, technical specifications, and stock status",
  },
  "inventory-search": {
    title: "Part & Alternative Search",
    subtitle: "Search exact supplier inventory, compare specifications, and review alternatives",
  },
  "seller-console": {
    title: "Supplier Response Workspace",
    subtitle: "Respond to active SOS requests with spare-part availability and quotes",
  },
};

const PAGE_META = IS_JUDGE_MODE
  ? BASE_PAGE_META
  : {
      ...BASE_PAGE_META,
      "api-testing": {
        title: "API Testing",
        subtitle: "Inspect live Spring Boot endpoints, HTTP status codes, and JSON payloads",
      },
    };

function readPageFromHash() {
  const hash = window.location.hash.replace(/^#/, "");
  return PAGE_META[hash] ? hash : "dashboard";
}

export default function App() {
  const [currentPage, setCurrentPage] = useState(readPageFromHash);
  const [createdNotice, setCreatedNotice] = useState(null);
  const [newSosPrefill, setNewSosPrefill] = useState(null);

  const sos = useSos();

  useEffect(() => {
    const onHashChange = () => {
      const nextPage = readPageFromHash();
      if (nextPage !== "new-sos") {
        setNewSosPrefill(null);
      }
      setCurrentPage(nextPage);
    };
    window.addEventListener("hashchange", onHashChange);
    return () => window.removeEventListener("hashchange", onHashChange);
  }, []);

  function navigate(page, options) {
    if (!PAGE_META[page]) return;
    sos.clearError();
    const trimmedPrefill =
      page === "new-sos" && typeof options?.prefillPart === "string"
        ? options.prefillPart.trim()
        : "";
    setNewSosPrefill(trimmedPrefill || null);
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
    setCreatedNotice(null);
    try {
      await sos.refreshRequest(id);
      navigate("active");
    } catch {
      navigate("active");
    }
  }

  const meta = PAGE_META[currentPage] || PAGE_META.dashboard;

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
          activeAlternatives={sos.activeAlternatives}
          sessionRequests={sos.sessionRequests}
          onNavigate={navigate}
          onSelectSessionRequest={handleSelectSessionRequest}
        />
      )}

      {currentPage === "new-sos" && (
        <NewSos
          submitting={sos.submitting}
          error={sos.error}
          prefillPart={newSosPrefill}
          onClearError={sos.clearError}
          onCreateSos={sos.createSos}
          onCreated={handleSosCreated}
        />
      )}

      {currentPage === "active" && (
        <ActiveRequest
          key={sos.activeRequest?.id ?? "none"}
          activeRequest={sos.activeRequest}
          activeAlternatives={sos.activeAlternatives}
          alternativesLoading={sos.alternativesLoading}
          alternativesError={sos.alternativesError}
          loading={sos.loading}
          submitting={sos.submitting}
          error={sos.error}
          autoPolling={sos.autoPolling}
          createdNotice={createdNotice}
          onDismissCreatedNotice={() => setCreatedNotice(null)}
          onToggleAutoPolling={sos.setAutoPolling}
          onClearError={sos.clearError}
          onClearAlternativesError={sos.clearAlternativesError}
          onRetryAlternatives={sos.syncAlternatives}
          onRefresh={sos.refreshRequest}
          onAcceptOffer={sos.acceptOffer}
          onNavigate={navigate}
        />
      )}

      {currentPage === "inventory" && <InventoryPage onNavigate={navigate} />}

      {currentPage === "inventory-search" && (
        <InventorySearchPage
          activeRequest={sos.activeRequest}
          onRefreshSos={sos.refreshRequest}
          onNavigate={navigate}
        />
      )}

      {currentPage === "seller-console" && (
        <SellerConsolePage
          activeRequest={sos.activeRequest}
          activeAlternatives={sos.activeAlternatives}
          sessionRequests={sos.sessionRequests}
          loading={sos.loading}
          submitting={sos.submitting}
          error={sos.error}
          onClearError={sos.clearError}
          onLoadRequest={sos.loadRequestIntoConsole}
          onSubmitReply={sos.submitReply}
        />
      )}

      {!IS_JUDGE_MODE && currentPage === "api-testing" && (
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
    </AppLayout>
  );
}
