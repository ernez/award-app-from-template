import { type ReactNode, useEffect } from 'react';
import { AuthProvider, useAuth } from 'react-oidc-context';

import { stripAuthParams } from './stripAuthParams';
import { userManager } from './userManager';

// react-oidc-context calls onSigninCallback only after a successful callback. When the callback fails (the user
// cancelled at the identity provider, access_denied, no matching state) the error parameters would stay in the address
// bar and replay the failure on every reload, so they are removed once the error is known.
function FailedCallbackCleanup() {
  const { error } = useAuth();
  useEffect(() => {
    if (error) {
      stripAuthParams();
    }
  }, [error]);
  return null;
}

export function AuthRoot({ children }: { children: ReactNode }) {
  return (
    <AuthProvider userManager={userManager} onSigninCallback={stripAuthParams}>
      <FailedCallbackCleanup />
      {children}
    </AuthProvider>
  );
}
