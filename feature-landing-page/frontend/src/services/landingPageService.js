import axios from "axios";
import { getStoredUser, isBuilderAllowedRole } from "./wishlistService";

function assertBuilderAccess() {
  const user = getStoredUser();
  const role = String(user?.role || "STUDENT").toUpperCase();
  if (!user || !isBuilderAllowedRole(role)) {
    throw new Error("Forbidden: Only Instructors and Affiliates can manage landing pages.");
  }
  return role;
}

function roleHeaders() {
  const role = assertBuilderAccess();
  return { "X-User-Role": role };
}

const DEFAULT_API = typeof window !== "undefined" && window.location.hostname !== "localhost"
  ? "https://cse-470-edumarket.onrender.com"
  : "http://localhost:8080";
const BASE_URL = (import.meta.env.VITE_API_URL || DEFAULT_API).replace(/\/$/, "");
const API = `${BASE_URL}/api`;

// Direct Supabase PostgreSQL Data API (0ms spin-up, queries the live PostgreSQL database directly)
const SUPABASE_URL = "https://jvpjyptnrslljoiwxopw.supabase.co/rest/v1";
const SUPABASE_KEY =
  "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imp2cGp5cHRucnNsbGpvaXd4b3B3Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTQ5OTg1NzMsImV4cCI6MjExMDU3NDU3M30.mT0Zd9DXwFRuX9p9f2xBVqzVEEFZoy5dNI_SY5hUY0s";

const sbHeaders = {
  apikey: SUPABASE_KEY,
  Authorization: `Bearer ${SUPABASE_KEY}`,
  "Content-Type": "application/json",
};

function parseBlocks(content) {
  if (Array.isArray(content)) return content;
  if (typeof content === "string") {
    try {
      const parsed = JSON.parse(content);
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  }
  return [];
}

function toPageResponse(row) {
  const blocks = parseBlocks(row.content);
  return {
    pageId: row.page_id,
    title: row.title,
    slug: row.slug,
    courseId: row.course_id,
    instructorId: row.instructor_id,
    blocks,
    blockCount: blocks.length,
    createdAt: row.created_at,
  };
}

export async function fetchPages() {
  const headers = roleHeaders();
  try {
    const res = await axios.get(`${SUPABASE_URL}/landing_pages`, {
      headers: sbHeaders,
      params: {
        select: "page_id,instructor_id,course_id,title,slug,content,created_at",
        order: "page_id.desc",
      },
    });
    return (res.data || []).map(toPageResponse);
  } catch {
    return (await axios.get(`${API}/landing-pages`, { headers })).data;
  }
}

export async function fetchPage(id) {
  const headers = roleHeaders();
  try {
    const res = await axios.get(`${SUPABASE_URL}/landing_pages`, {
      headers: sbHeaders,
      params: {
        page_id: `eq.${Number(id)}`,
        select: "page_id,instructor_id,course_id,title,slug,content,created_at",
      },
    });
    if (Array.isArray(res.data) && res.data.length > 0) {
      return toPageResponse(res.data[0]);
    }
    throw new Error("Page not found");
  } catch {
    return (await axios.get(`${API}/landing-pages/${id}`, { headers })).data;
  }
}

export async function createPage(page) {
  const headers = roleHeaders();
  try {
    const res = await axios.post(
      `${SUPABASE_URL}/landing_pages`,
      {
        title: page.title,
        slug: page.slug,
        instructor_id: Number(page.instructorId),
        course_id: Number(page.courseId),
        content: page.blocks || [],
      },
      {
        headers: { ...sbHeaders, Prefer: "return=representation" },
      }
    );
    const created = Array.isArray(res.data) ? res.data[0] : res.data;
    return toPageResponse(created);
  } catch (e) {
    return (await axios.post(`${API}/landing-pages`, page, { headers })).data;
  }
}

export async function updatePage(id, page) {
  const headers = roleHeaders();
  try {
    const res = await axios.patch(
      `${SUPABASE_URL}/landing_pages`,
      {
        title: page.title,
        slug: page.slug,
        instructor_id: Number(page.instructorId),
        course_id: Number(page.courseId),
        content: page.blocks || [],
      },
      {
        headers: { ...sbHeaders, Prefer: "return=representation" },
        params: { page_id: `eq.${Number(id)}` },
      }
    );
    const updated = Array.isArray(res.data) ? res.data[0] : res.data;
    return toPageResponse(updated);
  } catch {
    return (await axios.put(`${API}/landing-pages/${id}`, page, { headers })).data;
  }
}

export async function deletePage(id) {
  const headers = roleHeaders();
  try {
    await axios.delete(`${SUPABASE_URL}/landing_pages`, {
      headers: sbHeaders,
      params: { page_id: `eq.${Number(id)}` },
    });
  } catch {
    await axios.delete(`${API}/landing-pages/${id}`, { headers });
  }
}

export async function fetchPublicPage(slug) {
  try {
    const res = await axios.get(`${SUPABASE_URL}/landing_pages`, {
      headers: sbHeaders,
      params: {
        slug: `eq.${slug}`,
        select: "page_id,instructor_id,course_id,title,slug,content,created_at",
      },
    });
    if (Array.isArray(res.data) && res.data.length > 0) {
      return toPageResponse(res.data[0]);
    }
    throw new Error("Page not found");
  } catch {
    return (await axios.get(`${API}/public/landing-pages/${encodeURIComponent(slug)}`)).data;
  }
}

/** Turns an axios error into a short sentence the user can read. */
export function errorMessage(error, fallback) {
  const data = error && error.response && error.response.data;
  return (data && (data.message || data.error)) || fallback;
}
