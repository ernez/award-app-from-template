import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { RoleGuard } from './RoleGuard';

const auth = vi.hoisted(() => ({
  current: {} as Record<string, unknown>,
}));

vi.mock('react-oidc-context', () => ({ useAuth: () => auth.current }));

function base64url(text: string): string {
  return btoa(text).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
}

function signedInWith(roles: string[] | undefined, name = 'Test User') {
  const payload = roles === undefined ? {} : { realm_access: { roles } };
  auth.current = {
    isAuthenticated: true,
    user: {
      access_token: `${base64url('{}')}.${base64url(JSON.stringify(payload))}.sig`,
      profile: { name },
    },
    signoutRedirect: vi.fn(),
  };
}

function renderGuard() {
  return render(
    <RoleGuard allowed={['admin', 'company']}>
      <p>protected content</p>
    </RoleGuard>,
  );
}

describe('RoleGuard', () => {
  beforeEach(() => {
    auth.current = {};
  });

  it('renders the children for an admin token', () => {
    signedInWith(['admin']);
    renderGuard();
    expect(screen.getByText('protected content')).toBeInTheDocument();
  });

  it('renders the children for a company token', () => {
    signedInWith(['company']);
    renderGuard();
    expect(screen.getByText('protected content')).toBeInTheDocument();
  });

  it('shows the not-available page for a shopper token', () => {
    signedInWith(['shopper']);
    renderGuard();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Not available' })).toBeInTheDocument();
  });

  it('shows the not-available page for a customer token', () => {
    signedInWith(['customer']);
    renderGuard();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Not available' })).toBeInTheDocument();
  });

  it('shows the not-available page for a token with no roles', () => {
    signedInWith(undefined);
    renderGuard();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Not available' })).toBeInTheDocument();
  });

  it('shows the not-available page for a garbled token', () => {
    auth.current = {
      isAuthenticated: true,
      user: { access_token: 'not-a-jwt', profile: {} },
      signoutRedirect: vi.fn(),
    };
    renderGuard();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Not available' })).toBeInTheDocument();
  });

  it('renders nothing when nobody is signed in', () => {
    auth.current = { isAuthenticated: false, user: undefined };
    const { container } = renderGuard();
    expect(container).toBeEmptyDOMElement();
  });

  it('does not open the guard for unknown roles', () => {
    signedInWith(['superuser', 'offline_access']);
    renderGuard();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
  });
});
