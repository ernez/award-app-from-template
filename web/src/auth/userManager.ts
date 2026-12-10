import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts';

import { oidcAuthority, oidcClientId } from '../config';

// The one UserManager of the app: Authorization Code with PKCE (the library default for response_type code),
// client `myaward-ui` in the local realm (the value comes from VITE_OIDC_CLIENT_ID).
// The user store is in memory, so access, refresh and ID tokens never reach web storage; a page reload
// starts a new sign-in redirect that Keycloak completes from its own SSO session cookie.
// The state store is left at the library default on purpose: it holds only the short-lived PKCE and
// redirect state that must survive the round trip to Keycloak, and the library removes it afterwards.
export const userManager = new UserManager({
  authority: oidcAuthority,
  client_id: oidcClientId,
  redirect_uri: `${window.location.origin}/`,
  post_logout_redirect_uri: `${window.location.origin}/`,
  response_type: 'code',
  scope: 'openid profile email',
  automaticSilentRenew: true,
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
});
