// Parameters the authorization server appends to the redirect URI, on success (code, state, session_state, iss)
// and on failure (error, error_description, error_uri). Leaving them in the address bar breaks silent renewal after a
// refresh, exposes the one-time code and replays a failed sign-in on every reload.
const CALLBACK_PARAMS = [
  'code',
  'state',
  'session_state',
  'iss',
  'error',
  'error_description',
  'error_uri',
];

/**
 * Replaces the history entry with the same URL minus the callback parameters. Used as `onSigninCallback` for
 * AuthProvider (successful callback) and by `AuthRoot` when the callback failed. A URL without callback parameters is
 * left alone.
 */
export function stripAuthParams(): void {
  const url = new URL(window.location.href);
  let removed = false;
  for (const name of CALLBACK_PARAMS) {
    if (url.searchParams.has(name)) {
      url.searchParams.delete(name);
      removed = true;
    }
  }
  if (!removed) {
    return;
  }
  window.history.replaceState({}, document.title, `${url.pathname}${url.search}${url.hash}`);
}
