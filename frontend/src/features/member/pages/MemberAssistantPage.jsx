import MemberAssistantChat from "../components/MemberAssistantChat.jsx";

export default function MemberAssistantPage() {
  return (
    <div className="page-dash">
      <header className="dash-head">
        <h1>AI Assistant</h1>
        <p className="muted">
          Get help with workouts, exercises, nutrition basics, live gym classes, and your FitSphere membership.
        </p>
      </header>

      <MemberAssistantChat />
    </div>
  );
}
