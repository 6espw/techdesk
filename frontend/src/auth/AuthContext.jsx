import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import * as authApi from '../api/authApi.js';
import { onUnauthorized, refreshCsrfToken } from '../api/client.js';

const AuthContext = createContext(null);

/**
 * Knows who is logged in. On start-up it asks the backend (GET /api/auth/me) whether the
 * session cookie still belongs to a logged-in user.
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [checkingSession, setCheckingSession] = useState(true);

  useEffect(() => {
    // Any 401 from the API means the session expired: show the login page again.
    onUnauthorized(() => setUser(null));

    authApi.fetchCurrentUser()
      .then(setUser)
      .catch(() => setUser(null))
      .finally(() => setCheckingSession(false));
  }, []);

  const login = useCallback(async (email, password) => {
    await refreshCsrfToken();
    const loggedInUser = await authApi.login(email, password);
    // The session changed, so fetch a token that belongs to it.
    await refreshCsrfToken();
    setUser(loggedInUser);
    return loggedInUser;
  }, []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } finally {
      setUser(null);
      // Logout deletes the CSRF cookie; get a new one for the next login.
      await refreshCsrfToken().catch(() => {});
    }
  }, []);

  const value = useMemo(
    () => ({ user, checkingSession, login, logout }),
    [user, checkingSession, login, logout],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
  return useContext(AuthContext);
}
