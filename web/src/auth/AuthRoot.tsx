import type { ReactNode } from 'react';
import { AuthProvider } from 'react-oidc-context';

import { stripAuthParams } from './stripAuthParams';
import { userManager } from './userManager';

export function AuthRoot({ children }: { children: ReactNode }) {
  return (
    <AuthProvider userManager={userManager} onSigninCallback={stripAuthParams}>
      {children}
    </AuthProvider>
  );
}
