import SellerConsole from "../components/seller/SellerConsole.jsx";

export default function SellerConsolePage({
  activeRequest,
  activeAlternatives,
  sessionRequests,
  loading,
  submitting,
  error,
  onClearError,
  onLoadRequest,
  onSubmitReply,
}) {
  return (
    <SellerConsole
      activeRequest={activeRequest}
      activeAlternatives={activeAlternatives}
      sessionRequests={sessionRequests}
      loading={loading}
      submitting={submitting}
      error={error}
      onClearError={onClearError}
      onLoadRequest={onLoadRequest}
      onSubmitReply={onSubmitReply}
    />
  );
}
