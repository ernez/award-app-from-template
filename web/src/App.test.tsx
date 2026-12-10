import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { App } from './App';

const auth = vi.hoisted(() => ({
  current: {} as Record<string, unknown>,
}));

vi.mock('react-oidc-context', () => ({ useAuth: () => auth.current }));

function base64url(text: string): string {
  return btoa(text).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
}

const signinRedirect = vi.fn();
const signoutRedirect = vi.fn();

function signedInWith(roles: string[]) {
  auth.current = {
    isLoading: false,
    isAuthenticated: true,
    user: {
      access_token: `${base64url('{}')}.${base64url(JSON.stringify({ realm_access: { roles } }))}.sig`,
      profile: { name: 'Sam Shopper' },
    },
    signinRedirect,
    signoutRedirect,
  };
}

function renderApp() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <App />
    </QueryClientProvider>,
  );
}

function stubProfile() {
  vi.stubGlobal(
    'fetch',
    vi.fn(
      async () =>
        new Response(
          JSON.stringify({ subject: 's1', displayName: 'Ada Admin', roles: ['admin'] }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
    ),
  );
}

describe('App', () => {
  beforeEach(() => {
    signinRedirect.mockReset();
    signoutRedirect.mockReset();
    auth.current = {};
  });

  it('shows the loading text while the session is being restored', () => {
    auth.current = { isLoading: true, isAuthenticated: false };
    renderApp();
    expect(screen.getByRole('status')).toHaveTextContent('Loading...');
  });

  it('offers both sign-in buttons when nobody is signed in', async () => {
    auth.current = { isLoading: false, isAuthenticated: false, signinRedirect, signoutRedirect };
    renderApp();

    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(signinRedirect).toHaveBeenCalledWith();

    await userEvent.click(screen.getByRole('button', { name: 'Sign in with Google' }));
    expect(signinRedirect).toHaveBeenLastCalledWith({
      extraQueryParams: { kc_idp_hint: 'google' },
    });
  });

  it('shows a localized message when sign-in failed, never the library error text', () => {
    auth.current = {
      isLoading: false,
      isAuthenticated: false,
      error: new Error('library-internal-detail'),
      signinRedirect,
    };
    renderApp();
    expect(screen.getByRole('alert')).toHaveTextContent('Sign-in did not complete');
    expect(document.body).not.toHaveTextContent('library-internal-detail');
  });

  it('shows the profile to an admin and signs out through the identity provider', async () => {
    signedInWith(['admin']);
    stubProfile();
    renderApp();

    expect(await screen.findByText('Ada Admin')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    expect(signoutRedirect).toHaveBeenCalledTimes(1);
  });

  it('shows the not-available page to a shopper, without calling the API, and signs out', async () => {
    signedInWith(['shopper']);
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    renderApp();

    expect(screen.getByRole('heading', { name: 'Not available' })).toBeInTheDocument();
    expect(screen.getByText('Signed in as Sam Shopper')).toBeInTheDocument();
    expect(screen.queryByText('Your profile')).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    expect(signoutRedirect).toHaveBeenCalledTimes(1);
  });

  it('moves focus to the heading of the not-available page', () => {
    signedInWith(['customer']);
    renderApp();
    expect(screen.getByRole('heading', { name: 'Not available' })).toHaveFocus();
  });

  it('switches the whole interface to Bosnian and back, from the sign-in page', async () => {
    auth.current = { isLoading: false, isAuthenticated: false, signinRedirect };
    renderApp();
    const english = screen.getByRole('button', { name: 'English' });
    const bosnian = screen.getByRole('button', { name: 'Bosanski' });
    expect(english).toHaveAttribute('aria-pressed', 'true');
    expect(bosnian).toHaveAttribute('aria-pressed', 'false');

    await userEvent.click(bosnian);
    expect(screen.getByRole('heading', { name: 'Prijava' })).toBeInTheDocument();
    expect(bosnian).toHaveAttribute('aria-pressed', 'true');

    await userEvent.click(english);
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });
});
