import React, { useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import {
  getStoredUser,
  isBuilderAllowedRole,
  loginBuilderUser,
} from "../services/wishlistService";
import "../styles/builder.css";

/**
 * RBAC guard for Feature 8 (Dynamic Landing Page Builder).
 * Only Instructors, Affiliates, and Admins can create/edit/manage landing pages.
 * Recognizes either the main RBAC AuthContext session or the Student Portal session.
 */
export default function BuilderRoleGuard({ children }) {
  const { user: authUser, isAuthenticated } = useAuth();
  const [portalUser, setPortalUser] = useState(() => getStoredUser());
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const activeUser = (isAuthenticated && authUser) ? authUser : portalUser;
  const currentRole = String(activeUser?.role || "").toUpperCase();

  if (activeUser && isBuilderAllowedRole(currentRole)) {
    return children;
  }

  async function handleMarketingLogin(e) {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const authed = await loginBuilderUser(email, password);
      setPortalUser(authed);
    } catch (err) {
      setError(err.message || "Invalid credentials or insufficient role permissions.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="lp-admin-wrapper" style={{ minHeight: "100vh" }}>
      <nav className="site-navbar">
        <div className="nav-container">
          <Link to="/" className="nav-brand">
            <span className="brand-icon">🎓</span>
            <span className="brand-text">
              Edu<strong>Market</strong>
            </span>
          </Link>
          <div className="nav-actions">
            <Link to="/" className="nav-back-btn">
              ← Back to Home
            </Link>
          </div>
        </div>
      </nav>

      <div style={{ maxWidth: 460, margin: "64px auto", padding: "0 20px" }}>
        <div
          style={{
            background: "#ffffff",
            border: "1px solid #e2e8f0",
            borderRadius: 14,
            padding: 28,
            boxShadow: "0 6px 24px rgba(15, 23, 42, 0.08)",
          }}
        >
          <h2 style={{ margin: "0 0 8px", color: "#0f172a" }}>Landing Page Builder Access</h2>
          <p style={{ margin: "0 0 18px", color: "#475569", fontSize: 14 }}>
            Restricted to <strong>INSTRUCTOR</strong>, <strong>AFFILIATE</strong>, and <strong>ADMIN</strong> accounts.
            {activeUser && (
              <>
                {" "}Currently signed in as <strong>{activeUser.name}</strong> ({currentRole || "UNKNOWN"}).
              </>
            )}
          </p>

          {error && (
            <p className="error" style={{ marginBottom: 14 }}>
              ⚠ {error}
            </p>
          )}

          <form onSubmit={handleMarketingLogin} style={{ display: "grid", gap: 12 }}>
            <label style={{ display: "grid", gap: 4, fontSize: 13, fontWeight: 600 }}>
              Email
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
                placeholder="instructor@edumarket.test"
                style={{
                  padding: "9px 12px",
                  borderRadius: 8,
                  border: "1px solid #cbd5e1",
                  fontSize: 14,
                }}
              />
            </label>
            <label style={{ display: "grid", gap: 4, fontSize: 13, fontWeight: 600 }}>
              Password
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                style={{
                  padding: "9px 12px",
                  borderRadius: 8,
                  border: "1px solid #cbd5e1",
                  fontSize: 14,
                }}
              />
            </label>
            <button type="submit" className="btn" disabled={loading}>
              {loading ? "Signing in..." : "Sign in to Builder"}
            </button>
          </form>

          <p style={{ marginTop: 16, fontSize: 13, color: "#64748b", textAlign: "center" }}>
            Or sign in via the main <Link to="/workspace">RBAC Workspace</Link>.
          </p>
        </div>
      </div>
    </div>
  );
}
