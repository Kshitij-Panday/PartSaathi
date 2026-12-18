import { Suspense, lazy, useEffect, useState } from "react";
import AppLayout from "./components/layout/AppLayout.jsx";
import AccountGate, { useAccount } from "./auth/Account.jsx";
import LoadingSpinner from "./components/common/LoadingSpinner.jsx";
import { IS_JUDGE_MODE } from "./config/appMode.js";
import { useSos } from "./hooks/useSos.js";
import ActiveRequest from "./pages/ActiveRequest.jsx";
import ApiTesting from "./pages/ApiTesting.jsx";
import Dashboard from "./pages/Dashboard.jsx";
import InventoryPage from "./pages/InventoryPage.jsx";
import InventorySearchPage from "./pages/InventorySearchPage.jsx";
import RequestFeed from "./auth/RequestFeed.jsx";
import NewSos from "./pages/NewSos.jsx";
import SellerConsolePage from "./pages/SellerConsolePage.jsx";
import RiderSimulationPage from "./pages/RiderSimulationPage.jsx";

const OcrSpike = lazy(() => import("./pages/OcrSpike.jsx"));
const DeliveryTrackingPage = lazy(() => import("./pages/DeliveryTrackingPage.jsx"));

const BASE_PAGE_META = {
  inbox: {
    title: "Supplier inbox",
    subtitle: "Review incoming requests, your quotes and accepted offers",
  },
  history: {
    title: "Request history",
    subtitle: "Track every SOS raised by your account across sessions",
  },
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
  "delivery-tracking": {
    title: "Delivery & Logistics Tracking",
    subtitle: "Manage fulfillment method, simulated rider map, and 4-digit OTP confirmation",
  },
  "rider-demo": {
    title: "Simulated Rider Console (Demo)",
    subtitle: "Demo rider actions for THIRD_PARTY deliveries — no external courier connected",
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
  "api-testing": { title: "API Testing", subtitle: "Inspect authorized API requests and responses" },
  "ocr-spike": {
    title: "PaddleOCR Spike (Isolated)",
    subtitle: "Feasibility test page — not connected to SOS workflow",
  },
};

export default function App() {
  return <AccountGate><Workspace /></AccountGate>;
}

function Workspace() {
  const { pages } = useAccount();
  function readPageFromHash() {
    const page = window.location.hash.slice(1);
    return pages.includes(page) ? page : pages[0];
  }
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
    if (!pages.includes(page)) return;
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

  const meta = BASE_PAGE_META[currentPage];

  return (
    <AppLayout
      currentPage={currentPage}
      pageTitle={meta.title}
      pageSubtitle={meta.subtitle}
      onNavigate={navigate}
      activeRequest={sos.activeRequest}
      apiConnected={sos.apiConnected}
    >
      {(currentPage === "history" || currentPage === "inbox") && (
        <RequestFeed key={currentPage} page={currentPage} onNavigate={navigate}
          onOpen={async id => {
            setCreatedNotice(null);
            const selected = await sos.refreshRequest(id);
            if (selected && readPageFromHash() === currentPage) {
              navigate(currentPage === "inbox" ? "seller-console" : "active");
            }
          }} />
      )}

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

      {currentPage === "delivery-tracking" && (
        <Suspense
          fallback={
            <div className="card">
              <LoadingSpinner label="Loading delivery tracking..." />
            </div>
          }
        >
          <DeliveryTrackingPage activeRequest={sos.activeRequest} onNavigate={navigate} />
        </Suspense>
      )}

      {currentPage === "rider-demo" && <RiderSimulationPage />}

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
