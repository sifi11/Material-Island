import { hexToOklch, oklchToHex, tonalPalette, TONES } from '../oklch';

function channels(hex: string): number[] {
  const clean = hex.replace('#', '');
  return [0, 2, 4].map((offset) => parseInt(clean.slice(offset, offset + 2), 16));
}

describe('oklch color engine', () => {
  it('round-trips the Material default seed within one channel step', () => {
    const seed = '#6750A4';
    const { L, C, h } = hexToOklch(seed);
    const roundTrip = oklchToHex(L, C, h);
    const before = channels(seed);
    const after = channels(roundTrip);
    before.forEach((value, index) => {
      expect(Math.abs(value - after[index])).toBeLessThanOrEqual(2);
    });
  });

  it('produces a full tonal palette with dark low tones and light high tones', () => {
    const palette = tonalPalette(300, 0.12);
    expect(palette).toHaveLength(TONES.length);
    palette.forEach((hex) => expect(hex).toMatch(/^#[0-9A-F]{6}$/i));

    const luminance = (hex: string) => {
      const [r, g, b] = channels(hex);
      return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    };
    expect(luminance(palette[0])).toBeLessThan(20);
    expect(luminance(palette[palette.length - 1])).toBeGreaterThan(240);
  });

  it('keeps lightness monotonic across tones', () => {
    const palette = tonalPalette(120, 0.1);
    const luminance = (hex: string) => {
      const [r, g, b] = channels(hex);
      return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    };
    for (let i = 1; i < palette.length; i += 1) {
      expect(luminance(palette[i])).toBeGreaterThan(luminance(palette[i - 1]));
    }
  });

  it('handles short hex input', () => {
    const { L, C, h } = hexToOklch('#0F0');
    expect(oklchToHex(L, C, h)).toMatch(/^#[0-9A-F]{6}$/i);
  });
});
