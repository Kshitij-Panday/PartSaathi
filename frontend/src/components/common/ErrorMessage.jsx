import { AlertIcon, CloseIcon } from "./Icons.jsx";

export default function ErrorMessage({ message, onDismiss }) {
  if (!message) return null;
  return (
    <div className="alert alert-error" role="alert">
      <div className="row" style={{ gap: "8px", flexWrap: "nowrap" }}>
        <AlertIcon size={17} />
        <span>{message}</span>
      </div>
      {onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          aria-label="Dismiss error"
          className="btn btn-ghost btn-sm"
          style={{ padding: "2px 6px", color: "inherit" }}
        >
          <CloseIcon size={14} />
        </button>
      )}
    </div>
  );
}
