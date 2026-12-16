import { useAuth } from "../context/AuthContext";

export default function ProtectedWorkspace({ allowedRoles = [], children, fallback = null }) {
  const { isAuthenticated, user, loading } = useAuth();

  if (loading) {
    return <p>Verifying session and role permissions...</p>;
  }

  if (!isAuthenticated || !user) {
    return (
      fallback || (
        <div className="rbac-denied">
          <h3>Authentication Required</h3>
          <p>Sign in with an authorized account to enter this workspace.</p>
        </div>
      )
    );
  }

  if (allowedRoles.length > 0 && !allowedRoles.includes(user.role)) {
    return (
      fallback || (
        <div className="rbac-denied">
          <h3>Workspace Access Denied (403)</h3>
          <p>
            Your role (<strong>{user.role}</strong>) is not permitted to access this workspace (
            <strong>{allowedRoles.join(", ")}</strong> only).
          </p>
        </div>
      )
    );
  }

  return children;
}
