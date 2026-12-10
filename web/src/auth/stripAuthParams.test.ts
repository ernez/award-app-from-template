import { afterEach, describe, expect, it, vi } from 'vitest';

import { stripAuthParams } from './stripAuthParams';

describe('stripAuthParams', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    window.history.replaceState({}, '', '/');
  });

  it('removes the callback parameters and keeps the path', () => {
    window.history.replaceState(
      {},
      '',
      '/profile?code=abc&state=xyz&session_state=s1&iss=http%3A%2F%2Fidp',
    );
    const spy = vi.spyOn(window.history, 'replaceState');

    stripAuthParams();

    expect(spy).toHaveBeenCalledTimes(1);
    expect(window.location.pathname).toBe('/profile');
    expect(window.location.search).toBe('');
  });

  it('keeps parameters that do not belong to the callback', () => {
    window.history.replaceState({}, '', '/?code=abc&state=xyz&lang=bs&tab=2#section');

    stripAuthParams();

    const params = new URLSearchParams(window.location.search);
    expect(params.has('code')).toBe(false);
    expect(params.has('state')).toBe(false);
    expect(params.get('lang')).toBe('bs');
    expect(params.get('tab')).toBe('2');
    expect(window.location.hash).toBe('#section');
  });

  it('leaves a URL without callback parameters unchanged', () => {
    window.history.replaceState({}, '', '/plain?x=1');

    stripAuthParams();

    expect(window.location.pathname + window.location.search).toBe('/plain?x=1');
  });
});
