import { Link } from "react-router-dom";
import { useAsync } from "../../../hooks/useAsync.js";
import { classService } from "../../../services/classService.js";
import { planService } from "../../../services/planService.js";
import { trainerService } from "../../../services/trainerService.js";
import { formatTime, relativeDay, formatMoney, pluralize, initials } from "../../../utils/format.js";
import { Icon } from "../../../components/common/Icons.jsx";
import { useSlowHint } from "../../../hooks/useSlowHint.js";
import { GYM } from "../../../utils/gym.js";
import HeroSection from "../components/HeroSection.jsx";
import "./HomePage.css";

const MEMBERSHIP_HIGHLIGHTS = [
  { label: "No online payments", detail: "Cash or card at reception" },
  { label: "No self-sign-up", detail: "Staff create your login" },
  { label: "Book classes online", detail: "Reserve & cancel anytime" },
];

const MEMBERSHIP_STEPS = [
  {
    num: "1",
    tag: "At the reception desk",
    title: "Pay at the reception desk",
    text: "Choose a plan and pay in cash or by card at the gym. The team checks the payment on the spot.",
    metaLeft: "Cash or card",
    metaRight: "Verified on the spot",
  },
  {
    num: "2",
    tag: "Same visit",
    title: "Get your login",
    text: "Staff create your account and hand you an email and password. It works immediately.",
    metaLeft: "Email + password",
    metaRight: "Active immediately",
  },
  {
    num: "3",
    tag: "Online, anytime",
    title: "Book classes online",
    text: "Reserve a seat in any upcoming class while your subscription is valid, and cancel if plans change.",
    metaLeft: "Reserve & cancel",
    metaRight: "While subscription is valid",
  },
];

function buildPlanLayout(planList) {
  if (!planList.length) {
    return { featured: null, stack: [], overflow: [], baselineRate: 0, bestRate: 0 };
  }
  const enriched = planList.map((plan) => {
    const numericPrice = Number(plan.price);
    const months = Math.max(1, Number(plan.durationMonths) || 1);
    return {
      ...plan,
      numericPrice,
      months,
      perMonth: numericPrice / months,
    };
  });
  const baselineRate = Math.max(...enriched.map((p) => p.perMonth));
  const bestRate = Math.min(...enriched.map((p) => p.perMonth));
  const sorted = [...enriched].sort((a, b) => b.months - a.months || a.perMonth - b.perMonth);
  const [featured, ...rest] = sorted;
  return {
    featured,
    stack: rest.slice(0, 2),
    overflow: rest.slice(2),
    baselineRate,
    bestRate,
  };
}

function renderPlanCard(plan, { featured = false, baselineRate, bestRate }) {
  const saved = Math.round(baselineRate * plan.months - plan.numericPrice);
  const barWidth = Math.max(24, Math.min(100, Math.round((bestRate / plan.perMonth) * 100)));

  return (
    <article key={plan.id} className={`bento-plan ${featured ? "is-featured" : ""}`}>
      {featured ? (
        <>
          <div className="bento-plan-top">
            <span className="bento-badge bento-badge--gold">
              <span className="bento-badge-dot" aria-hidden="true" />
              Best value
            </span>
          </div>
          <h3 className="bento-plan-name">{plan.name}</h3>
          <p className="bento-plan-sub">{pluralize(plan.months, "month")} · full access</p>
        </>
      ) : (
        <div className="bento-plan-top">
          <div>
            <h3 className="bento-plan-name">{plan.name}</h3>
            <p className="bento-plan-sub">{pluralize(plan.months, "month")}</p>
          </div>
          <span className={`bento-badge ${saved > 0 ? "bento-badge--gold" : ""}`}>
            {saved > 0 ? `Save ${saved.toFixed(0)} ${GYM.currency}` : "Flexible"}
          </span>
        </div>
      )}

      <p className="bento-price">
        <strong>{plan.numericPrice.toFixed(0)}</strong>
        <span>{GYM.currency}</span>
      </p>

      {featured && saved > 0 && (
        <span className="bento-save-pill">
          Save {saved.toFixed(0)} {GYM.currency} vs monthly
        </span>
      )}

      {featured ? (
        <ul className="bento-includes">
          <li>
            <Icon.Check />
            <span>{pluralize(plan.months, "month")} of full gym floor access</span>
          </li>
          <li>
            <Icon.Check />
            <span>All scheduled classes included</span>
          </li>
          {plan.description && (
            <li>
              <Icon.Check />
              <span>{plan.description}</span>
            </li>
          )}
        </ul>
      ) : (
        <p className="bento-plan-desc">{plan.description}</p>
      )}

      <div className="bento-footer">
        <div className="bento-rate-row">
          <span>Cost per month</span>
          <strong>≈ {formatMoney(plan.perMonth)}</strong>
        </div>
        <div className="bento-bar" aria-hidden="true">
          <span className="bento-bar-fill" style={{ width: `${barWidth}%` }} />
        </div>
      </div>
    </article>
  );
}

export default function HomePage() {
  const classes = useAsync(() => classService.list(), []);
  const plans = useAsync(() => planService.list(), []);
  const trainers = useAsync(() => trainerService.list(), []);

  const board = (classes.data || []).slice(0, 7);
  const slow = useSlowHint(classes.loading);
  const planLayout = buildPlanLayout(plans.data || []);

  return (
    <>
      <HeroSection lead={GYM.heroLead} />

      {/* Live schedule overview + campus facts preserved below the hero */}
      <section id="live-schedule" className="hero section-overview">
        <div className="container hero-grid">
          <div className="hero-copy">
            <h2 className="overview-title">
              {GYM.heroTitle[0]}
              <br />
              <span className="hero-title-accent">{GYM.heroTitle[1]}</span>
            </h2>
            <p className="hero-lead">
              {GYM.heroLead}
            </p>
            <div className="hero-actions">
              <Link to="/classes" className="btn btn-primary btn-lg">
                See the full schedule
              </Link>
              <Link to="/plans" className="btn btn-outline-light btn-lg">
                Membership plans
              </Link>
            </div>
            <dl className="hero-facts">
              <div>
                <dt>Open</dt>
                <dd>{GYM.openToday}</dd>
              </div>
              <div>
                <dt>Trainers</dt>
                <dd>{trainers.data ? trainers.data.length : "—"}</dd>
              </div>
              <div>
                <dt>From</dt>
                <dd>{plans.data?.length ? formatMoney(Math.min(...plans.data.map((p) => p.price))) : "—"}</dd>
              </div>
            </dl>
          </div>

          <div className="board" aria-labelledby="board-title">
            <div className="board-head">
              <h2 id="board-title">Next up</h2>
              <span className="board-live">
                <span className="board-dot" aria-hidden="true" />
                Live schedule
              </span>
            </div>
            {classes.loading && (
              <p className="board-empty">{slow ? "Waking up the server. This can take up to a minute…" : "Loading sessions…"}</p>
            )}
            {classes.error && <p className="board-empty">The schedule is unavailable right now.</p>}
            {!classes.loading && !classes.error && board.length === 0 && (
              <p className="board-empty">No upcoming sessions have been scheduled yet.</p>
            )}
            {board.length > 0 && (
              <ol className="board-rows">
                {board.map((c) => {
                  const left = Math.max(c.capacity - c.activeBookingsCount, 0);
                  return (
                    <li key={c.id} className="board-row">
                      <span className="board-day">{relativeDay(c.classDate)}</span>
                      <span className="board-time">{formatTime(c.startTime)}</span>
                      <span className="board-name">
                        <span>{c.name}</span>
                        <small>{c.trainerName}</small>
                      </span>
                      <span className={`board-seats ${left === 0 ? "is-full" : left <= 3 ? "is-tight" : ""}`}>
                        {left === 0 ? "Full" : pluralize(left, "seat")}
                      </span>
                    </li>
                  );
                })}
              </ol>
            )}
            <Link to="/classes" className="board-more">
              Full schedule <Icon.Arrow />
            </Link>
          </div>
        </div>
      </section>

      {/* How it works — asymmetric editorial intro + vertical connected timeline */}
      <section className="lux-section">
        <div className="container editorial-split">
          <div className="editorial-intro">
            <p className="lux-eyebrow">How it works</p>
            <h2 className="lux-title">
              How membership <em>works.</em>
            </h2>
            <p className="lux-lead">
              No online payments, no self-sign-up. Three steps, all of them simple.
            </p>
            <ul className="editorial-facts">
              {MEMBERSHIP_HIGHLIGHTS.map((item) => (
                <li key={item.label}>
                  <span className="editorial-fact-label">
                    <span className="editorial-check" aria-hidden="true">
                      <Icon.Check />
                    </span>
                    {item.label}
                  </span>
                  <span className="editorial-fact-val">{item.detail}</span>
                </li>
              ))}
            </ul>
          </div>

          <ol className="lux-timeline">
            {MEMBERSHIP_STEPS.map((step) => (
              <li key={step.num} className="lux-step">
                <span className="lux-step-node" aria-hidden="true">
                  {step.num}
                </span>
                <div className="lux-step-body">
                  <p className="lux-step-tag">{step.tag}</p>
                  <h3>{step.title}</h3>
                  <p>{step.text}</p>
                  <div className="lux-step-meta">
                    <strong>{step.metaLeft}</strong>
                    <span>{step.metaRight}</span>
                  </div>
                </div>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* Plans — featured best-value Bento card + stacked comparative options */}
      <section id="membership-plans" className="lux-section lux-section--warm">
        <div className="container">
          <div className="lux-head-row">
            <div>
              <p className="lux-eyebrow">Membership plans</p>
              <h2 className="lux-title">
                Membership <em>plans.</em>
              </h2>
              <p className="lux-lead">Every plan includes the gym floor and all scheduled classes.</p>
            </div>
            <div className="lux-pill-nav">
              <a href="#membership-plans" className="lux-pill-btn is-active">
                Plans
              </a>
              <Link to="/plans" className="lux-pill-btn">
                Compare plans
              </Link>
            </div>
          </div>

          {plans.loading && <p className="muted">Loading plans…</p>}

          {planLayout.featured && (
            <div
              className={`bento-plans ${planLayout.stack.length > 1 ? "bento-plans--has-stack" : ""
                }`}
            >
              {renderPlanCard(planLayout.featured, {
                featured: true,
                baselineRate: planLayout.baselineRate,
                bestRate: planLayout.bestRate,
              })}
              {planLayout.stack.map((plan) =>
                renderPlanCard(plan, {
                  featured: false,
                  baselineRate: planLayout.baselineRate,
                  bestRate: planLayout.bestRate,
                })
              )}
              {planLayout.overflow.length > 0 && (
                <div className="bento-extra-grid">
                  {planLayout.overflow.map((plan) =>
                    renderPlanCard(plan, {
                      featured: false,
                      baselineRate: planLayout.baselineRate,
                      bestRate: planLayout.bestRate,
                    })
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      </section>

      {/* Trainers teaser + framed member login CTA */}
      <section className="lux-section">
        <div className="container">
          <div className="lux-head-row">
            <div>
              <p className="lux-eyebrow">Trainers</p>
              <h2 className="lux-title">
                Coached, not just <em>supervised.</em>
              </h2>
              <p className="lux-lead">
                Every class is led by a trainer with a specialty. Meet the team.
              </p>
            </div>
            <Link to="/trainers" className="lux-cta-btn">
              All trainers <Icon.Arrow />
            </Link>
          </div>

          <div className="lux-trainer-grid">
            {(trainers.data || []).slice(0, 4).map((t) => (
              <div key={t.id} className="lux-trainer-card">
                <span className="avatar avatar-lg" aria-hidden="true">
                  {initials(t.fullName)}
                </span>
                <div>
                  <strong>{t.fullName}</strong>
                  <span>{t.specialization}</span>
                </div>
              </div>
            ))}
          </div>

          <div className="lux-cta-banner">
            <div className="lux-cta-left">
              <span className="lux-cta-icon" aria-hidden="true">
                <Icon.User />
              </span>
              <div>
                <h2>Already a member?</h2>
                <p>Log in to book your next class and check your subscription.</p>
              </div>
            </div>
            <Link to="/login" className="lux-cta-btn">
              Member login <Icon.Arrow />
            </Link>
          </div>
        </div>
      </section>
    </>
  );
}
