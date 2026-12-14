"use client";

import { QueryClient, QueryClientProvider, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { ME_KEY, type Me } from "./useMe";

/**
 * TanStack Query for personal data loaded in the browser (LLD section 9). When the logged-in user changes, all held
 * data is cleared, so one person never sees another's data.
 */
export function Providers({ children }: { children: React.ReactNode }) {
  const [client] = useState(
    () => new QueryClient({ defaultOptions: { queries: { retry: 1, refetchOnWindowFocus: true } } }),
  );
  return (
    <QueryClientProvider client={client}>
      <ClearOnUserChange />
      {children}
    </QueryClientProvider>
  );
}

function ClearOnUserChange() {
  const queryClient = useQueryClient();
  const { data } = useQuery<Me>({ queryKey: ME_KEY, enabled: false });
  const previous = useRef<string | null | undefined>(undefined);
  const current = data ? (data.loggedIn ? `${data.email}` : null) : undefined;

  useEffect(() => {
    if (current === undefined) return;
    if (previous.current !== undefined && previous.current !== current) {
      queryClient.removeQueries({ predicate: (q) => q.queryKey[0] !== ME_KEY[0] });
    }
    previous.current = current;
  }, [current, queryClient]);
  return null;
}
