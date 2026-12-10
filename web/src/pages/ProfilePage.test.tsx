import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { User } from 'oidc-client-ts';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { userManager } from '../auth/userManager';
import { ProfilePage } from './ProfilePage';

const signoutRedirect = vi.hoisted(() => vi.fn());

vi.mock('react-oidc-context', () => ({ useAuth: () => ({ signoutRedirect }) }));

const SERVER_DETAIL = 'secret-server-detail-text';

function json(status: number, body: unknown, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
}

function stubFetch(...responses: Array<Response | Error>) {
  const fetchMock = vi.fn<(request: Request) => Promise<Response>>();
  for (const next of responses) {
    if (next instanceof Error) {
      fetchMock.mockRejectedValueOnce(next);
    } else {
      fetchMock.mockResolvedValueOnce(next);
    }
  }
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function renderPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ProfilePage />
    </QueryClientProvider>,
  );
}

const validBody = {
  subject: 'sub-1',
  displayName: 'Ada Admin',
  email: 'ada@example.test',
  roles: ['admin'],
};

describe('ProfilePage', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    signoutRedirect.mockReset();
  });

  it('shows name, email and role for a 200 body', async () => {
    stubFetch(json(200, validBody));
    renderPage();

    expect(await screen.findByText('Ada Admin')).toBeInTheDocument();
    expect(screen.getByText('ada@example.test')).toBeInTheDocument();
    expect(screen.getByText('Administrator')).toBeInTheDocument();
  });

  it('signs out through the identity provider, also while the profile failed to load', async () => {
    stubFetch(new Response(null, { status: 500 }));
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }));
    expect(signoutRedirect).toHaveBeenCalledTimes(1);
  });

  it('shows the loading state first', () => {
    stubFetch(json(200, validBody));
    renderPage();

    expect(screen.getByRole('status')).toHaveTextContent('Loading...');
  });

  it('omits the email row when the body has none', async () => {
    stubFetch(json(200, { subject: 'sub-2', displayName: 'No Mail', roles: ['company'] }));
    renderPage();

    expect(await screen.findByText('No Mail')).toBeInTheDocument();
    expect(screen.queryByText('Email')).not.toBeInTheDocument();
    expect(screen.getByText('Company')).toBeInTheDocument();
  });

  it('shows a generic label for a role the console does not know', async () => {
    stubFetch(json(200, { ...validBody, roles: ['superuser'] }));
    renderPage();

    expect(await screen.findByText('Unrecognised role')).toBeInTheDocument();
    expect(screen.queryByText('superuser')).not.toBeInTheDocument();
  });

  it.each([
    [401, 'Your session has ended. Please sign in again.'],
    [403, 'Your account is not allowed to view this information.'],
  ])('shows a localized error with retry for %i', async (status, message) => {
    stubFetch(new Response(null, { status }));
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('shows a localized error for a 500 Problem Details and never the server detail', async () => {
    stubFetch(
      json(
        500,
        { title: 'Internal Server Error', status: 500, detail: SERVER_DETAIL },
        'application/problem+json',
      ),
    );
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent('The service had a problem.');
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
    expect(document.body).not.toHaveTextContent(SERVER_DETAIL);
  });

  it('shows a localized error for a network failure', async () => {
    stubFetch(new TypeError('Failed to fetch'));
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent('The service could not be reached.');
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('treats a 200 body without the required subject as an error, not an empty page', async () => {
    stubFetch(json(200, { displayName: 'No Subject', roles: ['admin'] }));
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent('does not understand');
    expect(screen.queryByText('No Subject')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('refetches when the retry button is pressed', async () => {
    const fetchMock = stubFetch(new Response(null, { status: 503 }), json(200, validBody));
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Try again' }));

    expect(await screen.findByText('Ada Admin')).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('sends the access token of the signed-in user as a bearer token', async () => {
    vi.spyOn(userManager, 'getUser').mockResolvedValue({
      access_token: 'token-123',
      expired: false,
    } as User);
    const fetchMock = stubFetch(json(200, validBody));
    renderPage();

    await screen.findByText('Ada Admin');
    const request = fetchMock.mock.calls[0]?.[0];
    expect(request?.headers.get('Authorization')).toBe('Bearer token-123');
    expect(new URL(request?.url ?? '').pathname).toBe('/api/me');
  });

  it('sends no Authorization header when nobody is signed in', async () => {
    const fetchMock = stubFetch(json(200, validBody));
    renderPage();

    await screen.findByText('Ada Admin');
    expect(fetchMock.mock.calls[0]?.[0].headers.has('Authorization')).toBe(false);
  });

  it('drops the session on a 401 so the UI returns to sign-in', async () => {
    const removeUser = vi.spyOn(userManager, 'removeUser').mockResolvedValue();
    stubFetch(new Response(null, { status: 401 }));
    renderPage();

    await waitFor(() => expect(removeUser).toHaveBeenCalledTimes(1));
    await screen.findByRole('alert');
  });
});
