import { useEffect, useState } from "react";
import ProtectedWorkspace from "../components/ProtectedWorkspace";
import { useAuth } from "../context/AuthContext";
import { fetchRoleWorkspace } from "../services/authService";
import "../styles/rbac.css";

const REGISTER_ROLES = ["STUDENT", "INSTRUCTOR", "AFFILIATE"];
const WORKSPACE_ROLES = ["STUDENT", "INSTRUCTOR", "ADMIN", "AFFILIATE"];

function roleToSegment(role) {
  return (role || "STUDENT").toLowerCase();
}

export default function RbacWorkspacePage() {
  const { user, token, isAuthenticated, login, register, logout } = useAuth();

  const [mode, setMode] = useState("login");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const [role, setRole] = useState("STUDENT");
  const [major, setMajor] = useState("Computer Science");
  const [bio, setBio] = useState("");

  const [inspectedRole, setInspectedRole] = useState("STUDENT");
  const [workspaceData, setWorkspaceData] = useState(null);
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (user?.role) {
      setInspectedRole(user.role);
    }
  }, [user?.role]);

  useEffect(() => {
    if (!isAuthenticated || !user || !token) {
      setWorkspaceData(null);
      return;
    }
    let active = true;
    fetchRoleWorkspace(roleToSegment(inspectedRole), user.userId, token)
      .then((data) => {
        if (active) {
          setWorkspaceData(data);
          setError("");
        }
      })
      .catch((err) => {
        if (active) {
          setWorkspaceData(null);
          setError(err.message);
        }
      });

    return () => {
      active = false;
    };
  }, [isAuthenticated, user, token, inspectedRole]);

  async function handleAuthSubmit(e) {
    e.preventDefault();
    setSubmitting(true);
    setError("");
    try {
      if (mode === "login") {
        await login(email, password);
      } else {
        await register({
          name,
          email,
          password,
          phone,
          role,
          major,
          bio,
        });
      }
    } catch (err) {
      setError(err.message || "Authentication failed.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="rbac-shell">
      <header className="rbac-topbar">
        <div>
          <h2>EduMarket RBAC &amp; Isolated Workspaces</h2>
          <p className="rbac-sub">
            Role-scoped authentication, permission checks, and workspace isolation
          </p>
        </div>
        {isAuthenticated && user && (
          <div className="rbac-session-pill">
            <span>
              <strong>{user.name}</strong> ({user.role})
            </span>
            <button type="button" className="rbac-btn-ghost" onClick={logout}>
              Sign Out
            </button>
          </div>
        )}
      </header>

      {error && <div className="rbac-alert">{error}</div>}

      {!isAuthenticated ? (
        <div className="rbac-auth-card">
          <div className="rbac-tabs">
            <button
              type="button"
              className={mode === "login" ? "active" : ""}
              onClick={() => setMode("login")}
            >
              Sign In
            </button>
            <button
              type="button"
              className={mode === "register" ? "active" : ""}
              onClick={() => setMode("register")}
            >
              Register Account
            </button>
          </div>

          <form onSubmit={handleAuthSubmit} className="rbac-form">
            {mode === "register" && (
              <>
                <label>
                  Full Name
                  <input
                    type="text"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    required
                  />
                </label>
                <label>
                  Role
                  <select value={role} onChange={(e) => setRole(e.target.value)}>
                    {REGISTER_ROLES.map((r) => (
                      <option key={r} value={r}>
                        {r}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Phone (optional)
                  <input
                    type="text"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                  />
                </label>
                {role === "STUDENT" && (
                  <label>
                    Major
                    <input
                      type="text"
                      value={major}
                      onChange={(e) => setMajor(e.target.value)}
                    />
                  </label>
                )}
                {role === "INSTRUCTOR" && (
                  <label>
                    Instructor Bio
                    <input
                      type="text"
                      value={bio}
                      onChange={(e) => setBio(e.target.value)}
                    />
                  </label>
                )}
              </>
            )}

            <label>
              Email
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </label>

            <label>
              Password
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
            </label>

            <button type="submit" className="rbac-btn-primary" disabled={submitting}>
              {submitting ? "Please wait..." : mode === "login" ? "Sign In" : "Create Account"}
            </button>
          </form>
        </div>
      ) : (
        <div className="rbac-workspace-grid">
          <aside className="rbac-sidebar">
            <h3>Switch Workspace View</h3>
            <p className="rbac-hint">
              Test cross-role isolation by trying another role workspace:
            </p>
            {WORKSPACE_ROLES.map((r) => (
              <button
                key={r}
                type="button"
                className={`rbac-role-btn ${inspectedRole === r ? "selected" : ""}`}
                onClick={() => setInspectedRole(r)}
              >
                {r} Workspace
              </button>
            ))}

            <div className="rbac-perms">
              <h4>Granted Permissions</h4>
              <ul>
                {(user.permissions || []).map((perm) => (
                  <li key={perm}>{perm}</li>
                ))}
              </ul>
            </div>
          </aside>

          <main className="rbac-main">
            <ProtectedWorkspace allowedRoles={[inspectedRole]}>
              {workspaceData && (
                <div className="rbac-panel">
                  <div className="rbac-panel-head">
                    <h3>{workspaceData.workspaceTitle}</h3>
                    <span className="rbac-badge">{workspaceData.role}</span>
                  </div>
                  <p className="rbac-path">Route: {workspaceData.workspacePath}</p>

                  <div className="rbac-columns">
                    <div>
                      <h4>Allowed Workspace Modules</h4>
                      <ul>
                        {workspaceData.allowedModules.map((m) => (
                          <li key={m}>{m}</li>
                        ))}
                      </ul>
                    </div>
                    <div>
                      <h4>Isolated / Restricted Boundaries</h4>
                      <ul>
                        {workspaceData.restrictedModules.map((m) => (
                          <li key={m}>{m}</li>
                        ))}
                      </ul>
                    </div>
                  </div>
                </div>
              )}
            </ProtectedWorkspace>
          </main>
        </div>
      )}
    </div>
  );
}
