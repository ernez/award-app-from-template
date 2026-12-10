import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';

export function SignInPage() {
  const { t } = useTranslation();
  const auth = useAuth();

  return (
    <main>
      <h1>{t('signIn.title')}</h1>
      <p>{t('signIn.intro')}</p>
      {auth.error ? <p role="alert">{t('signIn.error')}</p> : null}
      <button type="button" onClick={() => void auth.signinRedirect()}>
        {t('signIn.submit')}
      </button>
      {/* Google is brokered by Keycloak: the hint only skips the provider chooser (D-04). */}
      <button
        type="button"
        onClick={() => void auth.signinRedirect({ extraQueryParams: { kc_idp_hint: 'google' } })}
      >
        {t('signIn.google')}
      </button>
    </main>
  );
}
