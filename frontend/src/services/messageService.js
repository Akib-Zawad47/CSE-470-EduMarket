const API_BASE = import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/api";

async function parseResponse(res) {
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const body = await res.json();
      if (body.message) message = body.message;
    } catch {
      // Ignore non-JSON error bodies
    }
    throw new Error(message);
  }
  if (res.status === 204) return null;
  return res.json();
}

export function getContacts(userId) {
  return fetch(`${API_BASE}/messages/contacts?userId=${encodeURIComponent(userId)}`).then(parseResponse);
}

export function getThreads(userId) {
  return fetch(`${API_BASE}/messages/threads?userId=${encodeURIComponent(userId)}`).then(parseResponse);
}

export function createOrGetThread(payload) {
  return fetch(`${API_BASE}/messages/threads`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(parseResponse);
}

export function getThreadMessages(threadId, userId, markRead = true) {
  return fetch(
    `${API_BASE}/messages/threads/${threadId}/messages?userId=${encodeURIComponent(userId)}&markRead=${markRead}`
  ).then(parseResponse);
}

export function sendMessage(threadId, payload) {
  return fetch(`${API_BASE}/messages/threads/${threadId}/messages`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(parseResponse);
}

export function markThreadRead(threadId, userId) {
  return fetch(
    `${API_BASE}/messages/threads/${threadId}/read?userId=${encodeURIComponent(userId)}`,
    { method: "PUT" }
  ).then(parseResponse);
}
