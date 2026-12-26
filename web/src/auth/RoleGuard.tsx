import type { ReactNode } from 'react';
import { useAuth } from 'react-oidc-context';

import { NotAvailablePage } from '../pages/NotAvailablePage';
import { rolesFromAccessToken, type Role } from './roles';

/** Hides UI from roles that may not use it. It is not a security boundary: the server authorises every call. */
export function RoleGuard({ allowed, children }: { allowed: Role[]; children: ReactNode }) {
  const auth = useAuth();

  if (!auth.isAuthenticated || !auth.user) {
    return null;
  }

  const roles = rolesFromAccessToken(auth.user.access_token);
  return roles.some((role) => allowed.includes(role)) ? <>{children}</> : <NotAvailablePage />;
}
