import { Link } from "react-router-dom";
import { GYM } from "../../utils/gym.js";

export default function Logo({ to = "/", light = false }) {
  return (
    <Link to={to} className={`logo ${light ? "logo-light" : ""}`} aria-label={`${GYM.name} home`}>
      <svg width="28" height="28" viewBox="0 0 64 64" aria-hidden="true">
        <rect width="64" height="64" rx="14" fill={light ? "#202020" : "#181818"} stroke="#333333" strokeWidth="2" />
        <path d="M14 20h36v7H24v6h22v7H24v10h-10z" fill="#F5F2EB" />
        <circle cx="50" cy="46" r="5" fill="#C5A46D" />
      </svg>
      <span>{GYM.name}</span>
    </Link>
  );
}
