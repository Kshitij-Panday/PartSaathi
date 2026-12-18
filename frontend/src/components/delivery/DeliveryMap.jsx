import { routePoint } from "../../utils/deliveryGeo.js";

const route = Array.from({ length: 41 }, (_, i) => routePoint(i / 40).join(",")).join(" ");

function Factory({ x, y, name, label }) {
  return (
    <g transform={`translate(${x} ${y})`}>
      <circle r="26" fill="#fff" stroke="#18386a" strokeWidth="3" />
      <path fill="#18386a" d="M-14 12V-6l10 6v-6L6 0v-14h7v26Z" />
      <rect x="-90" y="35" width="180" height="49" rx="9" fill="#112344" />
      <text textAnchor="middle" y="54" fill="#9fc3ff" fontSize="12" fontWeight="600">{label}</text>
      <text textAnchor="middle" y="73" fill="white" fontWeight="700">{name}</text>
    </g>
  );
}

export default function DeliveryMap({ progress }) {
  const [x, y] = routePoint(progress);
  return (
    <svg viewBox="0 0 800 320" role="img" aria-label="Simulated rider route from Hingna MIDC to MIHAN"
      style={{ width: "100%", borderRadius: 14, background: "#eaf1f6" }}>
      <defs>
        <pattern id="estate" width="144" height="80" patternUnits="userSpaceOnUse" patternTransform="rotate(-15)">
          <rect width="136" height="72" rx="7" fill="#d7e2e9" />
          <path d="M9 8h70v23H9zM9 40h70v23H9zM88 8h39v55H88z" fill="#c6d6e2" />
        </pattern>
      </defs>
      <rect width="800" height="320" fill="url(#estate)" />
      <path d="M575 -30Q485 70 540 150T470 350" stroke="#99d2ef" strokeWidth="30" fill="none"/>
      <path d="M-10 281L810 55M255 -20L340 355M32 -10L445 340" stroke="white" strokeWidth="12" fill="none" />
      <circle cx="400" cy="155" r="144" stroke="#5985b7" strokeDasharray="5 6" fill="#fff" fillOpacity=".28" />
      <polyline points={route} fill="none" stroke="white" strokeWidth="15" />
      <polyline points={route} fill="none" stroke="#7495c1" strokeWidth="7" strokeDasharray="10 6" />
      <polyline points={route} pathLength="100" strokeDasharray={`${100 * progress} 100`} fill="none" stroke="#174acc" strokeWidth="8" />
      <Factory x={100} y={93} name="Hingna MIDC" label="SUPPLIER" />
      <Factory x={700} y={219} name="MIHAN gate" label="BUYER" />
      <g style={{ transform: `translate(${x}px, ${y}px)`, transition: "transform 2s linear" }}>
        <circle r="26" fill="#ef5509" stroke="white" strokeWidth="4"/>
        <path d="M-15 -10H3V6H-15ZM5 -6H11L17 1V6H5Z" fill="white" />
        <circle cx="-8" cy="8" r="4" fill="white" stroke="#ef5509" />
        <circle cx="10" cy="8" r="4" fill="white" stroke="#ef5509" />
      </g>
      <text x="400" y="252" textAnchor="middle" fontSize="16" fontWeight="700" fill="#18386a">NAGPUR INDUSTRIAL CLUSTER</text>
      <text x="400" y="274" textAnchor="middle" fontSize="14" fill="#18386a">Simulated route · Not to scale</text>
    </svg>
  );
}
