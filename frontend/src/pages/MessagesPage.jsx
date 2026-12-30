import { useCallback, useEffect, useRef, useState } from "react";
import { useAuth } from "../context/AuthContext";
import {
  createOrGetThread,
  getContacts,
  getThreadMessages,
  getThreads,
  sendMessage,
} from "../services/messageService";
import "../styles/messages.css";

function formatTimestamp(isoString) {
  if (!isoString) return "";
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  return date.toLocaleString([], {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export default function MessagesPage() {
  const { user } = useAuth();
  const activeUserId = user?.userId;

  const [threads, setThreads] = useState([]);
  const [contacts, setContacts] = useState([]);
  const [selectedThreadId, setSelectedThreadId] = useState(null);
  const [messages, setMessages] = useState([]);

  const [newRecipientId, setNewRecipientId] = useState("");
  const [initialNote, setInitialNote] = useState("");
  const [draft, setDraft] = useState("");

  const [loadingThreads, setLoadingThreads] = useState(false);
  const [loadingMessages, setLoadingMessages] = useState(false);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");

  const messagesEndRef = useRef(null);

  const loadInboxData = useCallback(async (silent = false) => {
    if (!activeUserId) return;
    if (!silent) setLoadingThreads(true);
    try {
      const [threadList, contactList] = await Promise.all([
        getThreads(),
        getContacts().catch(() => []),
      ]);
      setThreads(threadList);
      setContacts(contactList);
      setSelectedThreadId((prev) => {
        if (prev && threadList.some((t) => t.threadId === prev)) return prev;
        return threadList.length > 0 ? threadList[0].threadId : null;
      });
      setError("");
    } catch (err) {
      if (!silent) setError(err.message || "Failed to load conversations.");
    } finally {
      if (!silent) setLoadingThreads(false);
    }
  }, [activeUserId]);

  const loadMessages = useCallback(async (threadId, silent = false) => {
    if (!threadId || !activeUserId) {
      setMessages([]);
      return;
    }
    if (!silent) setLoadingMessages(true);
    try {
      const list = await getThreadMessages(threadId, true);
      setMessages(list);
      setError("");
    } catch (err) {
      if (!silent) setError(err.message || "Failed to load messages.");
    } finally {
      if (!silent) setLoadingMessages(false);
    }
  }, [activeUserId]);

  useEffect(() => {
    loadInboxData();
  }, [loadInboxData]);

  useEffect(() => {
    loadMessages(selectedThreadId);
  }, [selectedThreadId, loadMessages]);

  useEffect(() => {
    if (!activeUserId) return;
    const interval = setInterval(() => {
      loadInboxData(true);
      if (selectedThreadId) {
        loadMessages(selectedThreadId, true);
      }
    }, 4000);
    return () => clearInterval(interval);
  }, [activeUserId, selectedThreadId, loadInboxData, loadMessages]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages.length, selectedThreadId]);

  async function handleStartThread(e) {
    e.preventDefault();
    if (!newRecipientId || !activeUserId) return;
    setSending(true);
    setError("");
    try {
      const created = await createOrGetThread({
        recipientUserId: Number(newRecipientId),
        initialMessage: initialNote.trim() || null,
      });
      setInitialNote("");
      setNewRecipientId("");
      await loadInboxData(true);
      setSelectedThreadId(created.threadId);
      await loadMessages(created.threadId, true);
    } catch (err) {
      setError(err.message || "Could not start conversation.");
    } finally {
      setSending(false);
    }
  }

  async function handleSendMessage(e) {
    e.preventDefault();
    if (!selectedThreadId || !draft.trim() || sending || !activeUserId) return;
    setSending(true);
    setError("");
    try {
      const createdMsg = await sendMessage(selectedThreadId, {
        content: draft.trim(),
      });
      setDraft("");
      setMessages((prev) => [...prev, createdMsg]);
      await loadInboxData(true);
    } catch (err) {
      setError(err.message || "Failed to send message.");
    } finally {
      setSending(false);
    }
  }

  function handleComposerKeyDown(e) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSendMessage(e);
    }
  }

  const activeThread = threads.find((t) => t.threadId === selectedThreadId) || null;

  return (
    <div className="dm-container">
      <header className="dm-header">
        <div>
          <h2>Direct Messages</h2>
          <p className="dm-subtitle">
            Signed in as <strong>{user?.name}</strong> ({user?.role})
          </p>
        </div>
        <div className="dm-user-bar">
          <button type="button" onClick={() => loadInboxData()}>
            Refresh
          </button>
        </div>
      </header>

      {error && <div className="dm-error">{error}</div>}

      <div className="dm-layout">
        <aside className="dm-sidebar">
          <form className="dm-new-thread" onSubmit={handleStartThread}>
            <h3>New Conversation</h3>
            <select
              value={newRecipientId}
              onChange={(e) => setNewRecipientId(e.target.value)}
              required
            >
              <option value="">Select recipient...</option>
              {contacts.map((c) => (
                <option key={c.userId} value={c.userId}>
                  {c.name} ({c.role})
                </option>
              ))}
            </select>
            <input
              type="text"
              placeholder="Optional first message..."
              value={initialNote}
              onChange={(e) => setInitialNote(e.target.value)}
            />
            <button type="submit" disabled={sending || !newRecipientId}>
              Start Chat
            </button>
          </form>

          <div className="dm-thread-list">
            <h3>Conversations</h3>
            {loadingThreads ? (
              <p className="dm-muted">Loading threads...</p>
            ) : threads.length === 0 ? (
              <p className="dm-muted">No conversations yet.</p>
            ) : (
              threads.map((thread) => {
                const isSelected = thread.threadId === selectedThreadId;
                return (
                  <button
                    key={thread.threadId}
                    type="button"
                    className={`dm-thread-item ${isSelected ? "active" : ""}`}
                    onClick={() => setSelectedThreadId(thread.threadId)}
                  >
                    <div className="dm-thread-top">
                      <span className="dm-thread-name">{thread.otherUserName}</span>
                      {thread.unreadCount > 0 && (
                        <span className="dm-badge">{thread.unreadCount}</span>
                      )}
                    </div>
                    <div className="dm-thread-role">{thread.otherUserRole}</div>
                    <div className="dm-thread-preview">{thread.lastMessage}</div>
                    <div className="dm-thread-time">{formatTimestamp(thread.lastMessageAt)}</div>
                  </button>
                );
              })
            )}
          </div>
        </aside>

        <section className="dm-chat-panel">
          {!activeThread ? (
            <div className="dm-empty-chat">
              Select a conversation on the left or start a new one.
            </div>
          ) : (
            <>
              <div className="dm-chat-header">
                <div>
                  <h3>{activeThread.otherUserName}</h3>
                  <span className="dm-role-tag">{activeThread.otherUserRole}</span>
                </div>
              </div>

              <div className="dm-messages">
                {loadingMessages ? (
                  <p className="dm-muted">Loading messages...</p>
                ) : messages.length === 0 ? (
                  <p className="dm-muted">No messages in this thread yet. Say hello!</p>
                ) : (
                  messages.map((msg) => {
                    const isMine = Number(msg.senderId) === Number(activeUserId);
                    return (
                      <div
                        key={msg.messageId}
                        className={`dm-bubble-row ${isMine ? "mine" : "theirs"}`}
                      >
                        <div className="dm-bubble">
                          <div className="dm-bubble-meta">
                            <span>{msg.senderName}</span>
                            <span>{formatTimestamp(msg.sentAt)}</span>
                          </div>
                          <p className="dm-bubble-text">{msg.content}</p>
                          {isMine && (
                            <div className="dm-read-status">
                              {msg.isRead ? "Read" : "Sent"}
                            </div>
                          )}
                        </div>
                      </div>
                    );
                  })
                )}
                <div ref={messagesEndRef} />
              </div>

              <form className="dm-composer" onSubmit={handleSendMessage}>
                <textarea
                  rows={2}
                  placeholder="Write a message... (Enter to send, Shift+Enter for new line)"
                  value={draft}
                  onChange={(e) => setDraft(e.target.value)}
                  onKeyDown={handleComposerKeyDown}
                />
                <button type="submit" disabled={sending || !draft.trim()}>
                  {sending ? "Sending..." : "Send"}
                </button>
              </form>
            </>
          )}
        </section>
      </div>
    </div>
  );
}
