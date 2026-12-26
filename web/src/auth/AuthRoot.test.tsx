import { render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { useAuth } from 'react-oidc-context';

import { AuthRoot } from './AuthRoot';

// Uses the real AuthProvider and the real userManager: a callback URL whose state is unknown to the store fails
// inside signinCallback without any network access, which is the failed-callback path of a cancelled sign-in.
function ErrorProbe() {
  const auth = useAuth();
  if (auth.isLoading) {
    return <p>loading</p>;
  }
  return <p role="status">{auth.error ? 'callback failed' : 'no error'}</p>;
}

describe('AuthRoot', () => {
  afterEach(() => {
    window.history.replaceState({}, '', '/');
  });

  it('removes the error parameters from the URL when the sign-in callback fails', async () => {
    window.history.replaceState(
      {},
      '',
      '/?error=access_denied&error_description=User%20cancelled&state=unknown-state',
    );

    render(
      <AuthRoot>
        <ErrorProbe />
      </AuthRoot>,
    );

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('callback failed'));
    await waitFor(() => expect(window.location.search).toBe(''));
    expect(window.location.pathname).toBe('/');
  });

  it('leaves the URL alone when there is no callback and no error', async () => {
    window.history.replaceState({}, '', '/profile?lang=bs');

    render(
      <AuthRoot>
        <ErrorProbe />
      </AuthRoot>,
    );

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('no error'));
    expect(window.location.pathname + window.location.search).toBe('/profile?lang=bs');
  });
});
