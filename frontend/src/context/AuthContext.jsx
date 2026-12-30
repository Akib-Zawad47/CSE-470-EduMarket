import { createContext, useCallback, useContext, useEffect, useState } from "react";
import {
  adminLoginUser,
  fetchCurrentUser,
  getStoredToken,
  loginUser,
  logoutUser,
  registerUser,
  setStoredToken,
} from "../services/authService";

const AuthContext = createContext(null);

function clearLegacyStorage() {
  localStorage.removeItem("edumarket_student");
  localStorage.removeItem("edumarket_student_user");
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getStoredToken());
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(() => Boolean(getStoredToken()));

  const applyAuthSession = useCallback((authPayload) => {
    clearLegacyStorage();
    if (authPayload?.token) {
      setStoredToken(authPayload.token);
      setToken(authPayload.token);
      setUser({
        userId: authPayload.userId,
        name: authPayload.name,
        email: authPayload.email,
        role: authPayload.role,
        workspacePath: authPayload.workspacePath,
        permissions: authPayload.permissions || [],
      });
    }
  }, []);

  const clearLocalSession = useCallback(() => {
    setStoredToken("");
    clearLegacyStorage();
    setToken("");
    setUser(null);
  }, []);

  const logout = useCallback(async () => {
    const activeToken = getStoredToken();
    clearLocalSession();
    if (activeToken) {
      try {
        await logoutUser(activeToken);
      } catch {
        // Token already cleared locally; ignore network/expiry errors on logout
      }
    }
  }, [clearLocalSession]);

  useEffect(() => {
    let active = true;
    if (!token) {
      setLoading(false);
      return undefined;
    }
    setLoading(true);
    fetchCurrentUser(token)
      .then((profile) => {
        if (active) setUser(profile);
      })
      .catch(() => {
        if (active) clearLocalSession();
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [token, clearLocalSession]);

  async function login(email, password) {
    const data = await loginUser({ email, password });
    applyAuthSession(data);
    return data;
  }

  async function adminLogin(email, password) {
    const data = await adminLoginUser({ email, password });
    if (String(data?.role || "").toUpperCase() !== "ADMIN") {
      throw new Error("Administrator privileges are required to sign in here.");
    }
    applyAuthSession(data);
    return data;
  }

  async function register(formData) {
    const data = await registerUser(formData);
    applyAuthSession(data);
    return data;
  }

  function hasPermission(permission) {
    return Boolean(user?.permissions?.includes(permission));
  }

  return (
    <AuthContext.Provider
      value={{
        token,
        user,
        loading,
        isAuthenticated: Boolean(user && token),
        login,
        adminLogin,
        register,
        logout,
        hasPermission,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
}
