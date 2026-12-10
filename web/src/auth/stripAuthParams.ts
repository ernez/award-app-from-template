// Parameters the authorization server appends to the redirect URI; leaving them in the address bar breaks
// silent renewal after a refresh and exposes the one-time code.
const CALLBACK_PARAMS = ['code', 'state', 'session_state', 'iss'];

/** `onSigninCallback` for AuthProvider: replaces the history entry with the same URL minus the callback parameters. */
export function stripAuthParams(): void {
  const url = new URL(window.location.href);
  for (const name of CALLBACK_PARAMS) {
    url.searchParams.delete(name);
  }
  window.history.replaceState({}, document.title, `${url.pathname}${url.search}${url.hash}`);
}
