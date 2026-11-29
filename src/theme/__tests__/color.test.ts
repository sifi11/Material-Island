import { buildScheme, DEFAULT_SEED, palettesFromSeed, schemeFor, withAlpha } from '../color';

describe('material color roles', () => {
  const palettes = palettesFromSeed(DEFAULT_SEED);

  it('builds a light scheme with readable contrast', () => {
    const scheme = buildScheme(palettes, false);
    expect(scheme.dark).toBe(false);
    expect(scheme.background).not.toBe(scheme.onBackground);
    expect(scheme.surface).not.toBe(scheme.onSurface);
    expect(scheme.primary).not.toBe(scheme.onPrimary);
  });

  it('builds a dark scheme whose surfaces are darker than its text', () => {
    const dark = buildScheme(palettes, true);
    const light = buildScheme(palettes, false);
    const luminance = (hex: string) => {
      const clean = hex.replace('#', '');
      const r = parseInt(clean.slice(0, 2), 16);
      const g = parseInt(clean.slice(2, 4), 16);
      const b = parseInt(clean.slice(4, 6), 16);
      return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    };
    expect(luminance(dark.background)).toBeLessThan(luminance(dark.onBackground));
    expect(luminance(light.background)).toBeGreaterThan(luminance(light.onBackground));
    expect(dark.island.text).not.toBe(dark.island.surface);
  });

  it('keeps the island dark in both themes', () => {
    const light = buildScheme(palettes, false);
    const hex = light.island.surface.replace('#', '');
    const r = parseInt(hex.slice(0, 2), 16);
    const g = parseInt(hex.slice(2, 4), 16);
    const b = parseInt(hex.slice(4, 6), 16);
    expect(r + g + b).toBeLessThan(160);
  });

  it('prefers wallpaper palettes only when dynamic color is on', () => {
    const system = {
      sdkInt: 36,
      dynamic: true,
      accent1: palettes.a1,
      accent2: palettes.a2,
      accent3: palettes.a3,
      neutral1: palettes.n1,
      neutral2: palettes.n2,
    };
    expect(schemeFor(system, true, null, true).source).toBe('system');
    expect(schemeFor(system, true, null, false).source).toBe('seed');
    expect(schemeFor(system, true, '#B3261E', true).source).toBe('seed');
    expect(schemeFor(null, true, null, true).source).toBe('seed');
  });

  it('ignores incomplete system palettes', () => {
    const broken = { dynamic: true, sdkInt: 36 } as unknown as Parameters<typeof schemeFor>[0];
    expect(schemeFor(broken, true, null, true).source).toBe('seed');
  });

  it('converts hex to rgba with clamped alpha', () => {
    expect(withAlpha('#FF0000', 0.5)).toBe('rgba(255, 0, 0, 0.5)');
    expect(withAlpha('#0f0', 2)).toBe('rgba(0, 255, 0, 1)');
    expect(withAlpha('#000000', -1)).toBe('rgba(0, 0, 0, 0)');
  });
});
