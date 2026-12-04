import { useEffect, useRef } from "react";
import { Link } from "react-router-dom";
import heroBgVideo from "../../../assets/hero-bg.mp4";
import { GYM } from "../../../utils/gym.js";
import "./HeroSection.css";

const WORDMARK_LETTERS = "FITSPHERE".split("");

export default function HeroSection({ lead = GYM.heroLead }) {
  const videoRef = useRef(null);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    // Guarantee muted flag before invoking play() for strict browser autoplay policies
    video.defaultMuted = true;
    video.muted = true;
    const playPromise = video.play();
    if (playPromise && typeof playPromise.catch === "function") {
      playPromise.catch(() => {});
    }
  }, []);

  return (
    <section className="fs-hero" aria-label="FitSphere Showcase">
      <video
        ref={videoRef}
        className="fs-hero__media"
        src={heroBgVideo}
        autoPlay
        loop
        muted
        playsInline
        preload="auto"
        disablePictureInPicture
        aria-hidden="true"
        tabIndex={-1}
      />

      <div className="fs-hero__content">
        <h1 className="fs-wordmark" aria-label={GYM.name}>
          {WORDMARK_LETTERS.map((letter, idx) => (
            <span key={idx} style={{ "--i": idx }} aria-hidden="true">
              {letter}
            </span>
          ))}
        </h1>

        <div className="fs-rule" aria-hidden="true" />

        <p className="fs-headline">
          <span className="fs-line">
            <span>Transform Your Body.</span>
          </span>
          <span className="fs-line">
            <span>
              <em>Elevate Your Life.</em>
            </span>
          </span>
        </p>

        {lead && <p className="fs-sub">{lead}</p>}

        <div className="fs-actions">
          <Link to="/plans" className="fs-btn fs-btn--solid">
            Start Your Journey
          </Link>
          <Link to="/classes" className="fs-btn fs-btn--ghost">
            Explore Programs
          </Link>
        </div>
      </div>

      <div className="fs-foot">
        <div className="fs-foot__meta">
          {GYM.address}
          <br />
          {GYM.phone}
        </div>

        <a className="fs-scroll" href="#live-schedule">
          <span>Scroll</span>
          <i aria-hidden="true" />
        </a>

        <div className="fs-foot__meta fs-foot__meta--right">
          Open Daily
          <br />
          {GYM.openToday}
        </div>
      </div>
    </section>
  );
}
