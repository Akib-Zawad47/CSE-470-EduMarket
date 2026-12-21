import { useEffect, useRef, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { API_BASE_URL } from '../services/apiClient';
import '../styles/corePages.css';

const SESSION_KEY = 'edumarket_chat_session_id';

const STARTER_PROMPTS = [
  'Which courses are best for beginners?',
  'Are there any active discounts or coupons?',
  'How do I enroll and get an invoice?',
  'Compare Python for Data Science and ML Basics',
];

const WELCOME_MESSAGE = {
  id: 'welcome',
  sender: 'bot',
  text: "Hello! I'm EduBot, your EduMarket AI Course Advisor. Ask me about courses, prices, discounts, instructors, enrollments, or payments.",
};

export default function ChatbotPage() {
  const { user } = useAuth();
  const [messages, setMessages] = useState([WELCOME_MESSAGE]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [sessionId, setSessionId] = useState(() => {
    const saved = localStorage.getItem(SESSION_KEY);
    return saved ? parseInt(saved, 10) : null;
  });
  const endRef = useRef(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, sending]);

  async function sendMessage(textToSend) {
    const text = (textToSend ?? input).trim();
    if (!text || sending) return;

    setMessages((prev) => [...prev, { id: `u-${Date.now()}`, sender: 'user', text }]);
    setInput('');
    setSending(true);

    try {
      const res = await fetch(`${API_BASE_URL}/api/chatbot/ask`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          userId: user?.userId || 1,
          sessionId: sessionId || null,
          message: text,
        }),
      });
      if (!res.ok) {
        throw new Error(`Request failed (${res.status})`);
      }
      const data = await res.json();
      if (data.sessionId) {
        setSessionId(data.sessionId);
        localStorage.setItem(SESSION_KEY, String(data.sessionId));
      }
      setMessages((prev) => [
        ...prev,
        { id: `b-${Date.now()}`, sender: 'bot', text: data.response || 'No reply received.' },
      ]);
    } catch {
      setMessages((prev) => [
        ...prev,
        {
          id: `e-${Date.now()}`,
          sender: 'bot',
          text: 'Unable to reach the EduBot backend right now. Please confirm Spring Boot is running on port 8080.',
        },
      ]);
    } finally {
      setSending(false);
    }
  }

  function handleClearChat() {
    localStorage.removeItem(SESSION_KEY);
    setSessionId(null);
    setMessages([WELCOME_MESSAGE]);
  }

  function handleSubmit(e) {
    e.preventDefault();
    sendMessage();
  }

  return (
    <div className="em-chat-shell">
      <section className="em-chat-card" aria-label="EduBot AI Course Advisor">
        <header className="em-chat-bar">
          <div className="em-chat-bar-title">
            <span className="em-chat-badge-icon">AI</span>
            <div>
              <h1>EduBot AI Course Advisor</h1>
              <p>
                {sessionId ? `Session #${sessionId}` : 'New session'} &middot; Powered by Spring AI &amp; Gemini
              </p>
            </div>
          </div>

          <div className="em-chat-bar-actions">
            <button type="button" className="em-chat-bar-btn" onClick={handleClearChat}>
              Clear Chat
            </button>
            <a
              href={`${API_BASE_URL}/chatbot.html`}
              target="_blank"
              rel="noreferrer"
              className="em-chat-bar-btn"
            >
              Standalone View &#8599;
            </a>
          </div>
        </header>

        <div className="em-chat-messages">
          {messages.map((msg) => (
            <div key={msg.id} className={`em-chat-row ${msg.sender}`}>
              <span className={`em-chat-avatar ${msg.sender}`}>
                {msg.sender === 'bot' ? 'AI' : 'YOU'}
              </span>
              <div className={`em-chat-bubble ${msg.sender}`}>{msg.text}</div>
            </div>
          ))}

          {sending && (
            <div className="em-chat-row bot">
              <span className="em-chat-avatar bot">AI</span>
              <div className="em-chat-bubble bot" style={{ color: 'var(--em-text-muted)' }}>
                EduBot is thinking...
              </div>
            </div>
          )}
          <div ref={endRef} />
        </div>

        <div className="em-chat-prompts">
          {STARTER_PROMPTS.map((prompt) => (
            <button
              key={prompt}
              type="button"
              className="em-prompt-chip"
              onClick={() => sendMessage(prompt)}
              disabled={sending}
            >
              {prompt}
            </button>
          ))}
        </div>

        <form onSubmit={handleSubmit} className="em-chat-input-row">
          <input
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="Ask about courses, discounts, instructors, or enrollment..."
            disabled={sending}
            aria-label="Message EduBot"
          />
          <button type="submit" className="em-btn-primary" disabled={sending || !input.trim()}>
            Send
          </button>
        </form>
      </section>
    </div>
  );
}
