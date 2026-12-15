import SellerConsole from "../components/seller/SellerConsole.jsx";

export default function SellerConsolePage({
  activeRequest,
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
