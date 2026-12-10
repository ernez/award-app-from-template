import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';

import { RoleGuard } from './auth/RoleGuard';
import type { Language } from './i18n';
import { ProfilePage } from './pages/ProfilePage';
import { SignInPage } from './pages/SignInPage';

const LANGUAGES: Language[] = ['en', 'bs'];

function LanguageSwitch() {
  const { t, i18n } = useTranslation();
  return (
    <div role="group" aria-label={t('language.label')}>
      {LANGUAGES.map((language) => (
        <button
          key={language}
          type="button"
          lang={language}
          aria-pressed={i18n.resolvedLanguage === language}
          onClick={() => void i18n.changeLanguage(language)}
        >
          {t(`language.${language}`)}
        </button>
      ))}
    </div>
  );
}

function Screen() {
  const { t } = useTranslation();
  const auth = useAuth();

  if (auth.isLoading) {
    return (
      <main>
        <p role="status">{t('common.loading')}</p>
      </main>
    );
  }

  if (!auth.isAuthenticated) {
    return <SignInPage />;
  }

  return (
    <RoleGuard allowed={['admin', 'company']}>
      <ProfilePage />
    </RoleGuard>
  );
}

export function App() {
  return (
    <>
      <LanguageSwitch />
      <Screen />
    </>
  );
}
