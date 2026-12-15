const VARIANT_MAP = {
  active: "badge-active",
  accepted: "badge-accepted",
  exact: "badge-exact",
  equivalent: "badge-equivalent",
  repair: "badge-repair",
  yes: "badge-yes",
  no: "badge-no",
  demo: "badge-demo",
  info: "badge-info",
  error: "badge-error",
  neutral: "badge-neutral",
};

export default function StatusBadge({ variant = "neutral", children }) {
  const cls = VARIANT_MAP[variant] || "badge-neutral";
  return <span className={`badge ${cls}`}>{children}</span>;
}
