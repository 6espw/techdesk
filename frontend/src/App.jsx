import { createBrowserRouter, Navigate, Outlet } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { AuthProvider, useAuth } from './auth/AuthContext.jsx';
import { RequireAuth, RequireRole } from './auth/RequireAuth.jsx';
import AppLayout from './components/AppLayout.jsx';
import { ToastProvider } from './components/Toast.jsx';
import AssetDetailPage from './pages/AssetDetailPage.jsx';
import AssetFormPage from './pages/AssetFormPage.jsx';
import AssetsPage from './pages/AssetsPage.jsx';
import DashboardPage from './pages/DashboardPage.jsx';
import InboxPage from './pages/InboxPage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import NotFoundPage from './pages/NotFoundPage.jsx';
import NotificationsPage from './pages/NotificationsPage.jsx';
import TicketCreatePage from './pages/TicketCreatePage.jsx';
import TicketDetailPage from './pages/TicketDetailPage.jsx';
import TicketsPage from './pages/TicketsPage.jsx';
import UsersPage from './pages/UsersPage.jsx';
import { ThemeProvider } from './theme/ThemeContext.jsx';
import { isStaff } from './utils/format.js';

const STAFF = ['ADMIN', 'TECHNICIAN'];

/** Staff start on the dashboard, regular users on their tickets. */
function HomeRedirect() {
  const { user } = useAuth();
  return <Navigate to={isStaff(user) ? '/dashboard' : '/tickets'} replace />;
}

const staffOnly = (element) => <RequireRole roles={STAFF}>{element}</RequireRole>;
const adminOnly = (element) => <RequireRole roles={['ADMIN']}>{element}</RequireRole>;

// A "data router" (instead of <BrowserRouter>) is needed for useBlocker, which warns before
// leaving a page with unsaved changes.
const router = createBrowserRouter([
  {
    element: <AuthProvider><Outlet /></AuthProvider>,
    children: [
      { path: '/login', element: <LoginPage /> },
      {
        element: <RequireAuth><AppLayout /></RequireAuth>,
        children: [
          { index: true, element: <HomeRedirect /> },
          { path: 'dashboard', element: staffOnly(<DashboardPage />) },
          { path: 'tickets', element: <TicketsPage /> },
          { path: 'tickets/new', element: <TicketCreatePage /> },
          { path: 'tickets/:id', element: <TicketDetailPage /> },
          { path: 'assets', element: <AssetsPage /> },
          { path: 'assets/new', element: staffOnly(<AssetFormPage />) },
          { path: 'assets/:id', element: <AssetDetailPage /> },
          { path: 'assets/:id/edit', element: staffOnly(<AssetFormPage />) },
          { path: 'inbox', element: <InboxPage /> },
          { path: 'users', element: adminOnly(<UsersPage />) },
          { path: 'notifications', element: adminOnly(<NotificationsPage />) },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
]);

export default function App() {
  return (
    <ThemeProvider>
      <ToastProvider>
        <RouterProvider router={router} />
      </ToastProvider>
    </ThemeProvider>
  );
}
