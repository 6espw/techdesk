import { Navigate, useLocation } from 'react-router';
import { EmptyState, LoadingState } from '../components/States.jsx';
import { useAuth } from './AuthContext.jsx';

/** Shows its children only to logged-in users; others are sent to the login page. */
export function RequireAuth({ children }) {
  const { user, checkingSession } = useAuth();
  const location = useLocation();

  if (checkingSession) {
    return <LoadingState label="Checking your session…" fullScreen />;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  return children;
}

/**
 * Shows its children only to the given roles. This only hides screens: the backend
 * enforces the same rules on every request.
 */
export function RequireRole({ roles, children }) {
  const { user } = useAuth();
  if (!roles.includes(user.role)) {
    return (
      <EmptyState
        icon="lock"
        title="Access restricted"
        message="Your role does not have access to this page."
      />
    );
  }
  return children;
}
