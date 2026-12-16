import { IS_JUDGE_MODE } from "../../config/appMode.js";

const WAVE_SECONDS = 30;

export default function RequestTimeline({ request }) {
  const isAccepted = request.accepted != null;
  const currentWave = Math.floor(request.seconds / WAVE_SECONDS) + 1;
  const yesCount = request.offers.filter((o) => o.reply?.yes).length;
  const noCount = request.offers.filter((o) => o.reply && !o.reply.yes).length;
  const acceptedOffer = isAccepted
    ? request.offers.find((o) => o.seller === request.accepted)
    : null;

  const steps = [
    {
      num: "Step 1",
      title: "SOS Raised",
      desc: `Request #${request.id} logged for ${request.part}.`,
      state: "done",
    },
    {
      num: "Step 2",
      title: "Suppliers Pinged",
      desc: `Wave ${currentWave} active (${request.offers.length} supplier${request.offers.length === 1 ? "" : "s"} notified).`,
      state: isAccepted ? "done" : "current",
    },
    {
      num: "Step 3",
      title: "Supplier Replies",
      desc:
        yesCount + noCount > 0
          ? `${yesCount} Yes, ${noCount} No received.`
          : "Waiting for supplier quotes.",
      state: yesCount > 0 ? "done" : isAccepted ? "done" : "current",
    },
    {
      num: "Step 4",
      title: "Offer Accepted",
      desc: isAccepted
        ? `Confirmed with ${acceptedOffer?.name || `Supplier #${request.accepted}`}.`
        : "Pending buyer confirmation.",
      state: isAccepted ? "done" : "pending",
    },
  ];

  return (
    <section className="card stack" aria-label="SOS Workflow Progress">
      <div className="row-between">
        <h3 className="card-title">Workflow Progress</h3>
        {!IS_JUDGE_MODE && (
          <span style={{ fontSize: "12px", color: "var(--text-muted)" }}>
            Rider dispatch &amp; OTP closure are upcoming backend milestones.
          </span>
        )}
      </div>
      <div className="timeline">
        {steps.map((step) => (
          <div key={step.num} className={`timeline-step ${step.state}`}>
            <span className="timeline-step-num">{step.num}</span>
            <span className="timeline-step-title">{step.title}</span>
            <span className="timeline-step-desc">{step.desc}</span>
          </div>
        ))}
      </div>
    </section>
  );
}
