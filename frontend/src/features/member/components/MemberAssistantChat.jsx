import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { Icon } from "../../../components/common/Icons.jsx";
import { Spinner } from "../../../components/common/Loading.jsx";
import { useAssistantChat } from "../context/AssistantContext.jsx";
import "./MemberAssistantChat.css";

const MAX_LENGTH = 1000;

const SUGGESTED_PROMPTS = [
  "Which classes are available this week?",
  "Explain my subscription status",
  "Suggest a 30-minute beginner workout",
  "What should I eat before a workout?",
];

function formatBubbleTime(iso) {
  if (!iso) return "";
  try {
    return new Date(iso).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  } catch {
    return "";
  }
}

/**
 * Renders **bold** inline segments safely without dangerouslySetInnerHTML.
 */
function renderInline(text) {
  const parts = String(text).split(/(\*\*[^*]+\*\*)/g);
  return parts.map((part, idx) => {
    if (part.startsWith("**") && part.endsWith("**") && part.length > 4) {
      return <strong key={idx}>{part.slice(2, -2)}</strong>;
    }
    return <span key={idx}>{part}</span>;
  });
}

/**
 * Formats plain text, bullet lists, and numbered lists cleanly into React nodes.
 */
function FormattedReply({ text }) {
  const lines = String(text || "").split(/\r?\n/);
  const blocks = [];
  let listItems = [];
  let listType = null;

  function flushList() {
    if (!listItems.length) return;
    const Tag = listType === "ol" ? "ol" : "ul";
    blocks.push(
      <Tag key={`list-${blocks.length}`} className="chat-list">
        {listItems.map((item, i) => (
          <li key={i}>{renderInline(item)}</li>
        ))}
      </Tag>
    );
    listItems = [];
    listType = null;
  }

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) {
      flushList();
      continue;
    }
    const bulletMatch = line.match(/^[-*•]\s+(.*)$/);
    const orderedMatch = line.match(/^\d+[.)]\s+(.*)$/);
    if (bulletMatch) {
      if (listType && listType !== "ul") flushList();
      listType = "ul";
      listItems.push(bulletMatch[1]);
    } else if (orderedMatch) {
      if (listType && listType !== "ol") flushList();
      listType = "ol";
      listItems.push(orderedMatch[1]);
    } else {
      flushList();
      blocks.push(<p key={`p-${blocks.length}`}>{renderInline(line)}</p>);
    }
  }
  flushList();

  return <div className="chat-rich-text">{blocks}</div>;
}

export default function MemberAssistantChat({ compact = false }) {
  const { messages, loading, error, failedPrompt, sendMessage, retryLast, clearChat, dismissError } =
    useAssistantChat();
  const [input, setInput] = useState("");
  const endRef = useRef(null);
  const inputRef = useRef(null);

  const hasUserMessages = messages.some((m) => !m.isWelcome);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }, [messages, loading, error]);

  async function handleSubmit(e) {
    e.preventDefault();
    const trimmed = input.trim();
    if (!trimmed || loading) return;
    setInput("");
    const ok = await sendMessage(trimmed);
    if (!ok) {
      // Keep conversation intact; user can click Retry or type again.
    }
    inputRef.current?.focus();
  }

  function handleKeyDown(e) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSubmit(e);
    }
  }

  function handlePromptChip(prompt) {
    if (loading) return;
    sendMessage(prompt);
  }

  const remaining = MAX_LENGTH - input.length;

  return (
    <section
      className={`assistant-card panel ${compact ? "assistant-compact" : "assistant-full"}`}
      aria-label="FitSphere AI Assistant"
    >
      <header className="assistant-head">
        <div className="assistant-title-wrap">
          <span className="assistant-badge" aria-hidden="true">
            <Icon.Sparkles />
          </span>
          <div>
            <h2>FitSphere AI Assistant</h2>
            <p className="muted small">
              Workouts, exercise form, nutrition basics, live classes &amp; your membership
            </p>
          </div>
        </div>
        <div className="assistant-head-actions">
          {compact && (
            <Link to="/member/assistant" className="btn btn-ghost btn-sm">
              Full view
            </Link>
          )}
          {hasUserMessages && (
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={clearChat}
              disabled={loading}
            >
              New chat
            </button>
          )}
        </div>
      </header>

      <div className="assistant-messages" role="log" aria-live="polite" aria-relevant="additions">
        {messages.map((msg) => {
          const isUser = msg.role === "user";
          return (
            <div
              key={msg.id}
              className={`chat-row ${isUser ? "chat-row-user" : "chat-row-ai"}`}
            >
              {!isUser && (
                <span className="chat-avatar" aria-hidden="true">
                  AI
                </span>
              )}
              <div className={`chat-bubble ${isUser ? "chat-bubble-user" : "chat-bubble-ai"}`}>
                <div className="chat-meta">
                  <span>{isUser ? "You" : "FitSphere AI"}</span>
                  <time dateTime={msg.createdAt}>{formatBubbleTime(msg.createdAt)}</time>
                </div>
                {isUser ? <p className="chat-plain">{msg.text}</p> : <FormattedReply text={msg.text} />}
              </div>
            </div>
          );
        })}

        {!hasUserMessages && !loading && (
          <div className="assistant-suggestions" aria-label="Suggested questions">
            {SUGGESTED_PROMPTS.map((prompt) => (
              <button
                key={prompt}
                type="button"
                className="suggestion-chip"
                onClick={() => handlePromptChip(prompt)}
              >
                {prompt}
              </button>
            ))}
          </div>
        )}

        {loading && (
          <div className="chat-row chat-row-ai" role="status">
            <span className="chat-avatar" aria-hidden="true">
              AI
            </span>
            <div className="chat-bubble chat-bubble-ai chat-bubble-loading">
              <Spinner size={16} />
              <span>FitSphere AI is thinking…</span>
            </div>
          </div>
        )}

        <div ref={endRef} />
      </div>

      {error && (
        <div className="assistant-error" role="alert">
          <div className="assistant-error-text">
            <strong>Couldn&apos;t send message:</strong> {error}
          </div>
          <div className="assistant-error-actions">
            {failedPrompt && (
              <button
                type="button"
                className="btn btn-sm btn-secondary"
                onClick={retryLast}
                disabled={loading}
              >
                Retry
              </button>
            )}
            <button
              type="button"
              className="btn btn-sm btn-ghost"
              onClick={dismissError}
            >
              Dismiss
            </button>
          </div>
        </div>
      )}

      <form className="assistant-composer" onSubmit={handleSubmit}>
        <label className="sr-only" htmlFor={compact ? "assistant-input-compact" : "assistant-input-full"}>
          Ask FitSphere AI
        </label>
        <textarea
          ref={inputRef}
          id={compact ? "assistant-input-compact" : "assistant-input-full"}
          rows={2}
          maxLength={MAX_LENGTH}
          placeholder="Ask about a workout, class schedule, nutrition basics, or your subscription…"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={handleKeyDown}
          disabled={loading}
        />
        <div className="assistant-composer-bar">
          <span className={`assistant-hint ${remaining < 100 ? "is-low" : ""}`}>
            {remaining < 150
              ? `${remaining} characters left`
              : "Press Enter to send · Shift+Enter for new line"}
          </span>
          <button
            type="submit"
            className="btn btn-primary"
            disabled={loading || !input.trim()}
          >
            {loading ? "Sending…" : "Send"}
            <Icon.Send />
          </button>
        </div>
      </form>

      <p className="assistant-disclaimer">
        General fitness and nutrition information is educational only and not medical advice. Consult a qualified
        healthcare professional for medical conditions or injuries.
      </p>
    </section>
  );
}
