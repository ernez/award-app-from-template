import { userManager } from '../auth/userManager';
import { client } from './generated/client.gen';

export type ApiErrorKind =
  'unauthorized' | 'forbidden' | 'server' | 'network' | 'contract' | 'unknown';

/**
 * Every failure of a generated call reaches the UI as this type. It carries a kind and the status only:
 * the server's Problem Details text is deliberately dropped so it can never be shown (web-spa-conventions).
 */
export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly status: number | undefined;

  constructor(kind: ApiErrorKind, status?: number) {
    super(`API call failed: ${kind}${status === undefined ? '' : ` (${status})`}`);
    this.name = 'ApiError';
    this.kind = kind;
    this.status = status;
  }
}

export function errorKind(error: unknown): ApiErrorKind {
  return error instanceof ApiError ? error.kind : 'unknown';
}

function classify(response: Response | undefined): ApiError {
  if (response === undefined) {
    return new ApiError('network');
  }
  if (response.ok) {
    // The call succeeded but the body failed the generated Zod schema: the server drifted from the contract.
    return new ApiError('contract', response.status);
  }
  if (response.status === 401) {
    return new ApiError('unauthorized', 401);
  }
  if (response.status === 403) {
    return new ApiError('forbidden', 403);
  }
  if (response.status >= 500) {
    return new ApiError('server', response.status);
  }
  return new ApiError('unknown', response.status);
}

// Same origin as the page: in development Vite proxies /api to the backend, in production the web server does.
client.setConfig({ baseUrl: window.location.origin });

client.interceptors.request.use(async (request) => {
  const user = await userManager.getUser();
  if (user !== null && !user.expired) {
    request.headers.set('Authorization', `Bearer ${user.access_token}`);
  }
  return request;
});

client.interceptors.response.use(async (response) => {
  if (response.status === 401) {
    // The session is no longer valid: dropping the user returns the UI to the sign-in page.
    await userManager.removeUser();
  }
  return response;
});

client.interceptors.error.use((_error, response) => classify(response));
