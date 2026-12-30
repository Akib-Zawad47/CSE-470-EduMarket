import { request } from "./apiClient";

export function getContacts() {
  return request("/api/messages/contacts");
}

export function getThreads() {
  return request("/api/messages/threads");
}

export function createOrGetThread(payload) {
  return request("/api/messages/threads", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function getThreadMessages(threadId, markRead = true) {
  return request(
    `/api/messages/threads/${encodeURIComponent(threadId)}/messages?markRead=${markRead}`
  );
}

export function sendMessage(threadId, payload) {
  return request(`/api/messages/threads/${encodeURIComponent(threadId)}/messages`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function markThreadRead(threadId) {
  return request(`/api/messages/threads/${encodeURIComponent(threadId)}/read`, {
    method: "PUT",
  });
}
