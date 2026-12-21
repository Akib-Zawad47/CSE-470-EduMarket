import React, { useState } from "react";
import { Link } from "react-router-dom";
import {
  getStoredUser,
  isBuilderAllowedRole,
  loginBuilderUser,
} from "../services/wishlistService";
import "../styles/builder.css";

/**
 * RBAC guard for Feature 8 (Dynamic Landing Page Builder).
 * Only Instructors, Affiliates, and Admins can create/edit/manage landing pages.
 * Students are blocked from the builder workspace.
 */
export default function BuilderRoleGuard({ children }) {
  const [user, setUser] = useState(() => getStoredUser());
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const currentRole = String(user?.role || "STUDENT").toUpperCase();
  if (user && isBuilderAllowedRole(currentRole)) {
    return children;
  }

  async function handleMarketingLogin(e) {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const authed = await loginBuilderUser(email, password);
      setUser(authed);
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
            <Link className="nav-back-btn" to="/dashboard">
              ← Student Dashboard
            </Link>
          </div>
        </div>
      </nav>

      <div
        className="lp-admin-body"
        style={{
          maxWidth: "560px",
          margin: "48px auto",
          background: "#ffffff",
          borderRadius: "16px",
          padding: "32px",
          boxShadow: "0 12px 32px rgba(15, 23, 42, 0.14)",
          color: "#0f172a",
        }}
      >
        <div style={{ fontSize: "34px", marginBottom: "8px" }}>🔒</div>
        <h1 style={{ margin: "0 0 8px", fontSize: "22px", color: "#0f172a" }}>
          Instructor &amp; Affiliate Access Only
        </h1>
        <p style={{ margin: "0 0 18px", fontSize: "14px", color: "#475569", lineHeight: 1.5 }}>
          Feature 8 (Dynamic Landing Page Builder) is restricted to{" "}
          <strong>Instructors</strong> and <strong>Affiliates</strong>. Students cannot create or modify promotional landing pages.
        </p>

        {user && (
          <div
            style={{
              background: "#fef2f2",
              border: "1px solid #fecaca",
              color: "#991b1b",
              padding: "12px 14px",
              borderRadius: "10px",
              fontSize: "13px",
              marginBottom: "20px",
            }}
          >
            Signed in as <strong>{user.name}</strong> ({user.email}) with role{" "}
            <strong>{currentRole}</strong>.
          </div>
        )}

        <form onSubmit={handleMarketingLogin} style={{ display: "flex", flexDirection: "column", gap: "12px" }}>
          <div style={{ fontWeight: 700, fontSize: "14px", color: "#1e293b" }}>
            Sign in with an Instructor or Affiliate account:
          </div>
          {error && (
            <div
              style={{
                background: "#fee2e2",
                color: "#991b1b",
                padding: "10px 12px",
                borderRadius: "8px",
                fontSize: "13px",
              }}
            >
              {error}
            </div>
          )}
          <input
            type="email"
            placeholder="Instructor or Affiliate Email (e.g. rahim@edumarket.test)"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
            style={{
              padding: "10px 12px",
              borderRadius: "8px",
              border: "1px solid #cbd5e1",
              fontSize: "14px",
            }}
          />
          <input
            type="password"
            placeholder="Password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
            style={{
              padding: "10px 12px",
              borderRadius: "8px",
              border: "1px solid #cbd5e1",
              fontSize: "14px",
            }}
          />
          <div style={{ display: "flex", gap: "10px", flexWrap: "wrap", marginTop: "4px" }}>
            <button
              type="submit"
              disabled={loading}
              className="btn"
              style={{ flex: 1, minWidth: "180px" }}
            >
              {loading ? "Verifying Role..." : "Sign In to Builder"}
            </button>
            <Link
              to="/dashboard"
              style={{
                padding: "10px 16px",
                borderRadius: "8px",
                border: "1px solid #cbd5e1",
                textDecoration: "none",
                color: "#334155",
                fontWeight: 600,
                fontSize: "14px",
                display: "inline-flex",
                alignItems: "center",
              }}
            >
              ← Back to Dashboard
            </Link>
          </div>
        </form>
      </div>
    </div>
  );
}
