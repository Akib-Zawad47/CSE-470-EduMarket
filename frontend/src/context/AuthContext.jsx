import { createContext, useCallback, useContext, useEffect, useState } from "react";
import {
  fetchCurrentUser,
  getStoredToken,
  loginUser,
  registerUser,
  setStoredToken,
} from "../services/authService";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getStoredToken());
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(() => Boolean(getStoredToken()));

  const applyAuthSession = useCallback((authPayload) => {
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
  }, []);

  const logout = useCallback(() => {
    setStoredToken("");
    setToken("");
    setUser(null);
  }, []);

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
        if (active) logout();
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [token, logout]);

  async function login(email, password) {
    const data = await loginUser({ email, password });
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
