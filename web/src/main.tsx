import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';

import './api/client';
import { App } from './App';
import { AuthRoot } from './auth/AuthRoot';
import './i18n';

// Failures are retried by the user through the retry button, never silently in the background.
const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });

const root = document.getElementById('root');
if (root === null) {
  throw new Error('Missing #root element in index.html');
}

createRoot(root).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <AuthRoot>
        <App />
      </AuthRoot>
    </QueryClientProvider>
  </StrictMode>,
);
