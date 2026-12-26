// Public OIDC settings, baked into the bundle at build time. Never put a secret here (web-spa-conventions).
function required(name: string, value: string | undefined): string {
  if (value === undefined || value.trim() === '') {
    throw new Error(`Missing ${name}: copy web/.env.example to web/.env.local and set it`);
  }
  return value;
}

export const oidcAuthority = required('VITE_OIDC_AUTHORITY', import.meta.env.VITE_OIDC_AUTHORITY);
export const oidcClientId = required('VITE_OIDC_CLIENT_ID', import.meta.env.VITE_OIDC_CLIENT_ID);
