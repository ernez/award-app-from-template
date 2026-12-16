import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';

import bs from './bs.json';
import en from './en.json';

export type Language = 'en' | 'bs';

/** Bosnian for a Bosnian browser language, English for everything else. Nothing is stored. */
export function initialLanguage(browserLanguage: string): Language {
  return browserLanguage.toLowerCase().startsWith('bs') ? 'bs' : 'en';
}

void i18n.use(initReactI18next).init({
  resources: { en: { translation: en }, bs: { translation: bs } },
  lng: initialLanguage(navigator.language),
  fallbackLng: 'en',
  // React escapes rendered values, so i18next must not escape them a second time.
  interpolation: { escapeValue: false },
});

// Screen readers and hyphenation follow the document language.
document.documentElement.lang = i18n.language;
i18n.on('languageChanged', (language) => {
  document.documentElement.lang = language;
});

export default i18n;
