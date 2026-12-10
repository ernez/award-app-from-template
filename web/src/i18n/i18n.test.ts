import { afterEach, describe, expect, it } from 'vitest';

import bs from './bs.json';
import en from './en.json';
import i18n, { initialLanguage } from './index';

function keysOf(value: unknown, prefix = ''): string[] {
  if (typeof value !== 'object' || value === null) {
    return [prefix];
  }
  return Object.entries(value).flatMap(([key, child]) =>
    keysOf(child, prefix ? `${prefix}.${key}` : key),
  );
}

function valuesOf(value: unknown): string[] {
  if (typeof value === 'string') {
    return [value];
  }
  if (typeof value === 'object' && value !== null) {
    return Object.values(value).flatMap(valuesOf);
  }
  return [];
}

function symmetricDifference(a: string[], b: string[]): string[] {
  const left = new Set(a);
  const right = new Set(b);
  return [...a.filter((key) => !right.has(key)), ...b.filter((key) => !left.has(key))];
}

describe('i18n catalogs', () => {
  afterEach(async () => {
    await i18n.changeLanguage('en');
  });

  it('en and bs have exactly the same keys', () => {
    expect(symmetricDifference(keysOf(en), keysOf(bs))).toEqual([]);
  });

  it('the key comparison reports a key that exists in one catalog only', () => {
    const withExtra = { ...bs, onlyHere: 'x' };
    expect(symmetricDifference(keysOf(en), keysOf(withExtra))).toEqual(['onlyHere']);
  });

  it('has no empty strings in either catalog', () => {
    for (const value of [...valuesOf(en), ...valuesOf(bs)]) {
      expect(value.trim()).not.toBe('');
    }
  });

  it('uses the same interpolation placeholders in both languages', () => {
    const placeholders = (text: string) =>
      [...text.matchAll(/{{\s*(\w+)\s*}}/g)].map((m) => m[1]).sort();
    const enKeys = keysOf(en);
    for (const key of enKeys) {
      const english = i18n.getResource('en', 'translation', key) as string;
      const bosnian = i18n.getResource('bs', 'translation', key) as string;
      expect(placeholders(bosnian)).toEqual(placeholders(english));
    }
  });

  it('changes a translated label when the language changes', async () => {
    expect(i18n.t('signIn.title')).toBe('Sign in');
    await i18n.changeLanguage('bs');
    expect(i18n.t('signIn.title')).toBe('Prijava');
  });

  it('keeps document.documentElement.lang in sync with the language', async () => {
    await i18n.changeLanguage('bs');
    expect(document.documentElement.lang).toBe('bs');
    await i18n.changeLanguage('en');
    expect(document.documentElement.lang).toBe('en');
  });

  it('starts in Bosnian only for a Bosnian browser language', () => {
    expect(initialLanguage('bs')).toBe('bs');
    expect(initialLanguage('bs-BA')).toBe('bs');
    expect(initialLanguage('BS-ba')).toBe('bs');
    expect(initialLanguage('en-US')).toBe('en');
    expect(initialLanguage('hr')).toBe('en');
    expect(initialLanguage('')).toBe('en');
  });
});
