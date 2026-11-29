/**
 * Small, dependency-free Oklch <-> sRGB implementation used to build tonal
 * palettes for custom accent seeds. Android 12+ palettes come straight from
 * the system, so this is only the fallback / custom-seed path.
 */

export const TONES = [0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 95, 99, 100] as const;

const clamp01 = (value: number) => Math.min(1, Math.max(0, value));

function srgbToLinear(channel: number): number {
  return channel <= 0.04045
    ? channel / 12.92
    : Math.pow((channel + 0.055) / 1.055, 2.4);
}

function linearToSrgb(channel: number): number {
  return channel <= 0.0031308
    ? channel * 12.92
    : 1.055 * Math.pow(channel, 1 / 2.4) - 0.055;
}

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '');
  const full =
    clean.length === 3
      ? clean
          .split('')
          .map((c) => c + c)
          .join('')
      : clean;
  const int = parseInt(full, 16);
  return [((int >> 16) & 255) / 255, ((int >> 8) & 255) / 255, (int & 255) / 255];
}

function rgbToHex(r: number, g: number, b: number): string {
  const toHex = (value: number) =>
    Math.round(clamp01(value) * 255)
      .toString(16)
      .padStart(2, '0');
  return `#${toHex(r)}${toHex(g)}${toHex(b)}`.toUpperCase();
}

function linearRgbToOklab(r: number, g: number, b: number) {
  const l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b;
  const m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b;
  const s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b;

  const l_ = Math.cbrt(l);
  const m_ = Math.cbrt(m);
  const s_ = Math.cbrt(s);

  return {
    L: 0.2104542553 * l_ + 0.793617785 * m_ - 0.0040720468 * s_,
    a: 1.9779984951 * l_ - 2.428592205 * m_ + 0.4505937099 * s_,
    b: 0.0259040371 * l_ + 0.7827717662 * m_ - 0.808675766 * s_,
  };
}

function oklabToLinearRgb(L: number, a: number, b: number) {
  const l_ = L + 0.3963377774 * a + 0.2158037573 * b;
  const m_ = L - 0.1055613458 * a - 0.0638541728 * b;
  const s_ = L - 0.0894841775 * a - 1.291485548 * b;

  const l = l_ * l_ * l_;
  const m = m_ * m_ * m_;
  const s = s_ * s_ * s_;

  return {
    r: 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    g: -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    b: -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  };
}

export type Oklch = { L: number; C: number; h: number };

export function hexToOklch(hex: string): Oklch {
  const [r, g, b] = hexToRgb(hex).map(srgbToLinear) as [number, number, number];
  const lab = linearRgbToOklab(r, g, b);
  const C = Math.sqrt(lab.a * lab.a + lab.b * lab.b);
  let h = (Math.atan2(lab.b, lab.a) * 180) / Math.PI;
  if (h < 0) h += 360;
  return { L: lab.L, C, h };
}

function oklchToLinearRgb(L: number, C: number, h: number) {
  const rad = (h * Math.PI) / 180;
  return oklabToLinearRgb(L, C * Math.cos(rad), C * Math.sin(rad));
}

function inGamut(rgb: { r: number; g: number; b: number }): boolean {
  const epsilon = 0.0001;
  return (
    rgb.r >= -epsilon &&
    rgb.r <= 1 + epsilon &&
    rgb.g >= -epsilon &&
    rgb.g <= 1 + epsilon &&
    rgb.b >= -epsilon &&
    rgb.b <= 1 + epsilon
  );
}

export function oklchToHex(L: number, C: number, h: number): string {
  let chroma = Math.max(0, C);
  let linear = oklchToLinearRgb(L, chroma, h);
  if (!inGamut(linear)) {
    let low = 0;
    let high = chroma;
    for (let i = 0; i < 24; i += 1) {
      const mid = (low + high) / 2;
      const test = oklchToLinearRgb(L, mid, h);
      if (inGamut(test)) {
        low = mid;
        linear = test;
      } else {
        high = mid;
      }
    }
    chroma = low;
    linear = oklchToLinearRgb(L, chroma, h);
  }
  return rgbToHex(
    linearToSrgb(clamp01(linear.r)),
    linearToSrgb(clamp01(linear.g)),
    linearToSrgb(clamp01(linear.b))
  );
}

export function tonalPalette(
  hue: number,
  chroma: number,
  tones: readonly number[] = TONES
): string[] {
  return tones.map((tone) => oklchToHex(tone / 100, chroma, hue));
}

export function toneFrom(palette: string[], tone: number): string {
  const index = TONES.indexOf(tone as (typeof TONES)[number]);
  if (index >= 0 && palette[index]) return palette[index];
  // Nearest available tone for unusual OEM palettes.
  let best = 0;
  let bestDelta = Infinity;
  TONES.forEach((value, i) => {
    if (!palette[i]) return;
    const delta = Math.abs(value - tone);
    if (delta < bestDelta) {
      best = i;
      bestDelta = delta;
    }
  });
  return palette[best] ?? '#000000';
}

export function hexToRgbTuple(hex: string): [number, number, number] {
  return hexToRgb(hex);
}
