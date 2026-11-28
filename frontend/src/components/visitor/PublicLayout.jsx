import { useState } from "react";
import { Link, NavLink, Outlet } from "react-router-dom";
import { homeFor, useAuth } from "../../context/AuthContext.jsx";
import Logo from "../common/Logo.jsx";
import { Icon } from "../common/Icons.jsx";
import { GYM } from "../../utils/gym.js";

const NAV = [
  { to: "/", label: "Home", end: true },
  { to: "/classes", label: "Classes" },
  { to: "/trainers", label: "Trainers" },
  { to: "/plans", label: "Membership" },
];

export default function PublicLayout() {
  const { user } = useAuth();
  const [open, setOpen] = useState(false);

  return (
    <div className="public">
      <header className="pub-header">
        <div className="container pub-header-inner">
          <Logo />
          <nav className={`pub-nav ${open ? "is-open" : ""}`} aria-label="Main">
            {NAV.map((item) => (
              <NavLink key={item.to} to={item.to} end={item.end} onClick={() => setOpen(false)}>
                {item.label}
              </NavLink>
            ))}
            <div className="pub-nav-cta">
              {user ? (
                <Link to={homeFor(user)} className="btn btn-primary" onClick={() => setOpen(false)}>
                  Open my dashboard
                </Link>
              ) : (
                <Link to="/login" className="btn btn-primary" onClick={() => setOpen(false)}>
                  Member login
                </Link>
              )}
            </div>
          </nav>
          <button
            type="button"
            className="icon-btn pub-menu"
            onClick={() => setOpen((v) => !v)}
            aria-expanded={open}
            aria-label={open ? "Close menu" : "Open menu"}
          >
            {open ? <Icon.Close /> : <Icon.Menu />}
          </button>
        </div>
      </header>

      <main className="pub-main">
        <Outlet />
      </main>

      <footer className="pub-footer">
        <div className="container pub-footer-inner">
          <div>
            <Logo light />
            <p className="pub-footer-text">
              {GYM.footerText}
            </p>
          </div>
          <div className="pub-footer-cols">
            <div>
              <h4>Hours</h4>
              {GYM.hours.map((line) => (
                <p key={line}>{line}</p>
              ))}
            </div>
            <div>
              <h4>Reception</h4>
              <p>{GYM.address}</p>
              <p>{GYM.phone}</p>
            </div>
            <div>
              <h4>Explore</h4>
              <p><Link to="/classes">Class schedule</Link></p>
              <p><Link to="/plans">Membership plans</Link></p>
              <p><Link to="/trainers">Trainers</Link></p>
            </div>
          </div>
        </div>
        <div className="container pub-footer-base">
          <span>© {new Date().getFullYear()} {GYM.name}</span>
          <span>{GYM.footerNote}</span>
        </div>
      </footer>
    </div>
  );
}
