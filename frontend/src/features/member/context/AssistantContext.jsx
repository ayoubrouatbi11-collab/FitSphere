import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { useAuth } from "../../../context/AuthContext.jsx";
import { assistantService } from "../../../services/assistantService.js";

const AssistantContext = createContext(null);

const MAX_HISTORY_SENT = 10;

function makeWelcomeMessage(firstName) {
  return {
    id: "welcome",
    role: "assistant",
    isWelcome: true,
    createdAt: new Date().toISOString(),
    text: `Hi ${firstName || "there"}! I'm FitSphere AI, your virtual fitness assistant. Ask me about workouts, exercise form, general nutrition basics, upcoming gym classes, your subscription, or navigating your member dashboard.`,
  };
}

export function AssistantProvider({ children }) {
  const { user } = useAuth();
  const firstName = user?.fullName?.split(" ")[0] || "";
  const [messages, setMessages] = useState(() => [makeWelcomeMessage(firstName)]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [failedPrompt, setFailedPrompt] = useState("");
  const abortRef = useRef(null);
  const userIdRef = useRef(user?.id);

  // Reset conversation state if the signed-in user changes.
  useEffect(() => {
    if (userIdRef.current !== user?.id) {
      userIdRef.current = user?.id;
      abortRef.current?.abort();
      setMessages([makeWelcomeMessage(firstName)]);
      setLoading(false);
      setError(null);
      setFailedPrompt("");
    }
  }, [user?.id, firstName]);

  useEffect(() => () => abortRef.current?.abort(), []);

  const clearChat = useCallback(() => {
    abortRef.current?.abort();
    setMessages([makeWelcomeMessage(firstName)]);
    setLoading(false);
    setError(null);
    setFailedPrompt("");
  }, [firstName]);

  const dismissError = useCallback(() => {
    setError(null);
  }, []);

  const sendMessage = useCallback(
    async (rawText, { skipUserBubble = false } = {}) => {
      const trimmed = (rawText || "").trim();
      if (!trimmed || loading) return false;

      // When retrying, exclude the trailing pending user bubble if it matches
      const baseMessages =
        skipUserBubble && messages.length > 0 && messages[messages.length - 1].role === "user"
          ? messages.slice(0, -1)
          : messages;

      const history = baseMessages
        .filter((m) => !m.isWelcome)
        .slice(-MAX_HISTORY_SENT)
        .map((m) => ({
          role: m.role,
          text: typeof m.text === "string" ? m.text.slice(0, 4000) : "",
        }));

      if (!skipUserBubble) {
        const userMsg = {
          id: `u-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          role: "user",
          text: trimmed,
          createdAt: new Date().toISOString(),
        };
        setMessages((prev) => [...prev, userMsg]);
      }

      setError(null);
      setFailedPrompt("");
      setLoading(true);

      const controller = new AbortController();
      abortRef.current = controller;

      try {
        const data = await assistantService.chat(trimmed, history, { signal: controller.signal });
        const aiMsg = {
          id: `a-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          role: "assistant",
          text: data?.reply || "I didn't receive a response. Please try asking again.",
          createdAt: new Date().toISOString(),
        };
        setMessages((prev) => [...prev, aiMsg]);
        return true;
      } catch (err) {
        if (err?.name === "AbortError") return false;
        setError(err?.message || "Something went wrong reaching FitSphere AI.");
        setFailedPrompt(trimmed);
        return false;
      } finally {
        if (abortRef.current === controller) {
          abortRef.current = null;
        }
        setLoading(false);
      }
    },
    [loading, messages]
  );

  const retryLast = useCallback(() => {
    if (!failedPrompt || loading) return;
    sendMessage(failedPrompt, { skipUserBubble: true });
  }, [failedPrompt, loading, sendMessage]);

  const value = useMemo(
    () => ({
      messages,
      loading,
      error,
      failedPrompt,
      sendMessage,
      retryLast,
      clearChat,
      dismissError,
    }),
    [messages, loading, error, failedPrompt, sendMessage, retryLast, clearChat, dismissError]
  );

  return <AssistantContext.Provider value={value}>{children}</AssistantContext.Provider>;
}

export function useAssistantChat() {
  const ctx = useContext(AssistantContext);
  if (!ctx) throw new Error("useAssistantChat must be used inside <AssistantProvider>");
  return ctx;
}
