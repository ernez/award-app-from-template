import { useQuery } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';

import { errorKind } from '../api/client';
import { getMeOptions } from '../api/generated/@tanstack/react-query.gen';

export function ProfilePage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const me = useQuery(getMeOptions());

  let content: ReactNode;
  if (me.isPending) {
    content = <p role="status">{t('common.loading')}</p>;
  } else if (me.isError) {
    // Only catalog text chosen by the failure kind; the server's detail text is never rendered.
    content = (
      <>
        <p role="alert">{t(`error.${errorKind(me.error)}`)}</p>
        <button type="button" onClick={() => void me.refetch()}>
          {t('common.retry')}
        </button>
      </>
    );
  } else {
    const profile = me.data;
    content = (
      <>
        <h1>{t('profile.title')}</h1>
        <dl>
          <dt>{t('profile.name')}</dt>
          <dd>{profile.displayName}</dd>
          {profile.email ? (
            <>
              <dt>{t('profile.email')}</dt>
              <dd>{profile.email}</dd>
            </>
          ) : null}
          <dt>{t('profile.roles')}</dt>
          <dd>
            {profile.roles
              .map((role) => t(`roles.${role}`, { defaultValue: t('profile.unknownRole') }))
              .join(', ')}
          </dd>
        </dl>
      </>
    );
  }

  return (
    <main>
      {content}
      <button type="button" onClick={() => void auth.signoutRedirect()}>
        {t('common.signOut')}
      </button>
    </main>
  );
}
