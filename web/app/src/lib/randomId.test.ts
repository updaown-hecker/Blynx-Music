import { expect, it, vi } from 'vitest';
import { randomId } from './randomId';

it('generates UUIDs when only getRandomValues is available on a LAN origin', () => {
  vi.stubGlobal('crypto', { getRandomValues: crypto.getRandomValues.bind(crypto) });
  try {
    const id = randomId();
    expect(id).toMatch(/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/);
    expect(randomId()).not.toBe(id);
  } finally {
    vi.unstubAllGlobals();
  }
});
