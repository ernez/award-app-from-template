import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';

export function NotAvailablePage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const heading = useRef<HTMLHeadingElement>(null);

  // Keyboard and screen-reader users land on the explanation after the redirect.
  useEffect(() => {
    heading.current?.focus();
  }, []);

  const profile = auth.user?.profile;
  const name = profile?.name ?? profile?.preferred_username ?? profile?.email ?? '';

  return (
    <main>
      <h1 ref={heading} tabIndex={-1}>
        {t('notAvailable.title')}
      </h1>
      <p>{t('notAvailable.body')}</p>
      {name ? <p>{t('notAvailable.signedInAs', { name })}</p> : null}
      <button type="button" onClick={() => void auth.signoutRedirect()}>
        {t('common.signOut')}
      </button>
    </main>
  );
}
