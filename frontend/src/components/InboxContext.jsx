import { createContext, useContext, useMemo } from 'react';
import { fetchUnreadCount } from '../api/inboxApi.js';
import { useApi } from '../hooks/useApi.js';

const InboxContext = createContext({ unread: 0, refresh: () => {} });

/** Polls the unread counter once for the whole app (bell, sidebar badge, notification center). */
export function InboxProvider({ children }) {
  const count = useApi(fetchUnreadCount, [], { refreshInterval: 30_000 });
  const unread = count.data?.unread ?? 0;
  const { refresh } = count;
  const value = useMemo(() => ({ unread, refresh }), [unread, refresh]);
  return <InboxContext.Provider value={value}>{children}</InboxContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useInbox() {
  return useContext(InboxContext);
}
