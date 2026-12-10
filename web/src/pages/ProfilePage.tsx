import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';

import { errorKind } from '../api/client';
import { getMeOptions } from '../api/generated/@tanstack/react-query.gen';

export function ProfilePage() {
  const { t } = useTranslation();
  const me = useQuery(getMeOptions());

  if (me.isPending) {
    return (
      <main>
        <p role="status">{t('common.loading')}</p>
      </main>
    );
  }

  if (me.isError) {
    // Only catalog text chosen by the failure kind; the server's detail text is never rendered.
    return (
      <main>
        <p role="alert">{t(`error.${errorKind(me.error)}`)}</p>
        <button type="button" onClick={() => void me.refetch()}>
          {t('common.retry')}
        </button>
      </main>
    );
  }

  const profile = me.data;
  return (
    <main>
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
    </main>
  );
}
