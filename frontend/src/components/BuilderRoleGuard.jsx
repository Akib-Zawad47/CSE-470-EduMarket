import React from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import { isBuilderAllowedRole } from "../services/wishlistService";
import "../styles/builder.css";

/**
 * RBAC guard for Feature 8 (Dynamic Landing Page Builder).
 * Only Instructors and Admins authenticated via AuthContext can manage landing pages.
 */
export default function BuilderRoleGuard({ children }) {
  const { user, isAuthenticated, loading } = useAuth();
  const currentRole = String(user?.role || "").toUpperCase();

  if (loading) {
    return (
      <div className="lp-admin-wrapper" style={{ minHeight: "100vh", padding: "64px 20px", textAlign: "center" }}>
        Verifying session...
      </div>
    );
  }

  if (isAuthenticated && user && isBuilderAllowedRole(currentRole)) {
    return children;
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
            Restricted to authenticated <strong>INSTRUCTOR</strong> and <strong>ADMIN</strong> accounts.
            {user && (
              <>
                {" "}Currently signed in as <strong>{user.name}</strong> ({currentRole || "UNKNOWN"}).
              </>
            )}
          </p>

          <Link to="/login" className="btn" style={{ display: "inline-block", textDecoration: "none" }}>
            Sign In with Authorized Account
          </Link>
        </div>
      </div>
    </div>
  );
}
