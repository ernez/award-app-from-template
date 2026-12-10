import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';

import { ProfilePage } from './pages/ProfilePage';
import { SignInPage } from './pages/SignInPage';

export function App() {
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

  return <ProfilePage />;
}
