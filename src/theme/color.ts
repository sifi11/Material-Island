import type { TonePalettes } from '../../modules/material-you';
import { hexToOklch, TONES, tonalPalette, toneFrom } from './oklch';

export type PaletteSet = {
  a1: string[];
  a2: string[];
  a3: string[];
  n1: string[];
  n2: string[];
};

export type MaterialScheme = {
  dark: boolean;
  primary: string;
  onPrimary: string;
  primaryContainer: string;
  onPrimaryContainer: string;
  inversePrimary: string;
  secondary: string;
  onSecondary: string;
  secondaryContainer: string;
  onSecondaryContainer: string;
  tertiary: string;
  onTertiary: string;
  tertiaryContainer: string;
  onTertiaryContainer: string;
  error: string;
  onError: string;
  errorContainer: string;
  onErrorContainer: string;
  background: string;
  onBackground: string;
  surface: string;
  onSurface: string;
  surfaceVariant: string;
  onSurfaceVariant: string;
  surfaceDim: string;
  surfaceBright: string;
  surfaceContainerLowest: string;
  surfaceContainerLow: string;
  surfaceContainer: string;
  surfaceContainerHigh: string;
  surfaceContainerHighest: string;
  outline: string;
  outlineVariant: string;
  inverseSurface: string;
  inverseOnSurface: string;
  shadow: string;
  scrim: string;
  success: string;
  warning: string;
  island: {
    surface: string;
    surfaceAlt: string;
    text: string;
    muted: string;
    accent: string;
    accentContainer: string;
    onAccentContainer: string;
    border: string;
    track: string;
    danger: string;
  };
};

export const DEFAULT_SEED = '#6750A4';

export const SEED_SWATCHES = [
  '#6750A4',
  '#006A6A',
  '#7D5260',
  '#B3261E',
  '#4C662B',
  '#8B5000',
  '#00639B',
  '#984061',
  '#5B5891',
  '#3F5F90',
] as const;

export function withAlpha(hex: string, alpha: number): string {
  const clean = hex.replace('#', '');
  const full =
    clean.length === 3
      ? clean
          .split('')
          .map((c) => c + c)
          .join('')
      : clean;
  const int = parseInt(full, 16);
  const r = (int >> 16) & 255;
  const g = (int >> 8) & 255;
  const b = int & 255;
  return `rgba(${r}, ${g}, ${b}, ${Math.min(1, Math.max(0, alpha))})`;
}

export function palettesFromSeed(seed: string): PaletteSet {
  const { C, h } = hexToOklch(seed);
  const chroma = Math.min(0.17, Math.max(0.09, C));
  return {
    a1: tonalPalette(h, chroma),
    a2: tonalPalette((h + 48) % 360, Math.max(0.075, chroma * 0.8)),
    a3: tonalPalette((h + 132) % 360, Math.max(0.085, chroma * 0.9)),
    n1: tonalPalette(h, 0.012),
    n2: tonalPalette(h, 0.024),
  };
}

export function palettesFromSystem(palettes: TonePalettes): PaletteSet | null {
  if (
    !palettes.dynamic ||
    !palettes.accent1?.length ||
    !palettes.accent2?.length ||
    !palettes.accent3?.length ||
    !palettes.neutral1?.length ||
    !palettes.neutral2?.length
  ) {
    return null;
  }
  return {
    a1: palettes.accent1,
    a2: palettes.accent2,
    a3: palettes.accent3,
    n1: palettes.neutral1,
    n2: palettes.neutral2,
  };
}

export function buildScheme(palettes: PaletteSet, dark: boolean): MaterialScheme {
  const t = (palette: string[], tone: number) => toneFrom(palette, tone);
  const a1 = palettes.a1;
  const a2 = palettes.a2;
  const a3 = palettes.a3;
  const n1 = palettes.n1;
  const n2 = palettes.n2;

  const primary = dark ? t(a1, 80) : t(a1, 40);
  const onPrimary = dark ? t(a1, 20) : t(a1, 100);
  const primaryContainer = dark ? t(a1, 30) : t(a1, 90);
  const onPrimaryContainer = dark ? t(a1, 90) : t(a1, 10);

  const islandSurface = dark ? t(n1, 12) : t(n1, 15);
  const islandSurfaceAlt = dark ? t(n1, 18) : t(n1, 22);
  const islandText = t(n1, 96);
  const islandMuted = dark ? t(n1, 78) : t(n1, 84);

  return {
    dark,
    primary,
    onPrimary,
    primaryContainer,
    onPrimaryContainer,
    inversePrimary: dark ? t(a1, 40) : t(a1, 80),
    secondary: dark ? t(a2, 80) : t(a2, 40),
    onSecondary: dark ? t(a2, 20) : t(a2, 100),
    secondaryContainer: dark ? t(a2, 30) : t(a2, 90),
    onSecondaryContainer: dark ? t(a2, 90) : t(a2, 10),
    tertiary: dark ? t(a3, 80) : t(a3, 40),
    onTertiary: dark ? t(a3, 20) : t(a3, 100),
    tertiaryContainer: dark ? t(a3, 30) : t(a3, 90),
    onTertiaryContainer: dark ? t(a3, 90) : t(a3, 10),
    error: dark ? '#F2B8B5' : '#B3261E',
    onError: dark ? '#601410' : '#FFFFFF',
    errorContainer: dark ? '#8C1D18' : '#F9DEDC',
    onErrorContainer: dark ? '#F9DEDC' : '#410E0B',
    background: dark ? t(n1, 6) : t(n1, 99),
    onBackground: dark ? t(n1, 90) : t(n1, 10),
    surface: dark ? t(n1, 6) : t(n1, 99),
    onSurface: dark ? t(n1, 90) : t(n1, 10),
    surfaceVariant: dark ? t(n2, 30) : t(n2, 90),
    onSurfaceVariant: dark ? t(n2, 80) : t(n2, 30),
    surfaceDim: dark ? t(n1, 6) : t(n1, 87),
    surfaceBright: dark ? t(n1, 24) : t(n1, 98),
    surfaceContainerLowest: dark ? t(n1, 4) : t(n1, 100),
    surfaceContainerLow: dark ? t(n1, 10) : t(n1, 96),
    surfaceContainer: dark ? t(n1, 12) : t(n1, 94),
    surfaceContainerHigh: dark ? t(n1, 17) : t(n1, 92),
    surfaceContainerHighest: dark ? t(n1, 22) : t(n1, 90),
    outline: dark ? t(n2, 60) : t(n2, 50),
    outlineVariant: dark ? t(n2, 30) : t(n2, 80),
    inverseSurface: dark ? t(n1, 90) : t(n1, 20),
    inverseOnSurface: dark ? t(n1, 20) : t(n1, 95),
    shadow: '#000000',
    scrim: '#000000',
    success: dark ? '#B5CC8E' : '#4C662B',
    warning: dark ? '#FFB95C' : '#8B5000',
    island: {
      surface: islandSurface,
      surfaceAlt: islandSurfaceAlt,
      text: islandText,
      muted: islandMuted,
      accent: dark ? t(a1, 85) : t(a1, 85),
      accentContainer: dark ? t(a1, 32) : t(a1, 30),
      onAccentContainer: t(a1, 95),
      border: withAlpha(dark ? t(a1, 80) : t(a1, 85), dark ? 0.24 : 0.3),
      track: withAlpha(islandText, 0.14),
      danger: '#FFB4AB',
    },
  };
}

export function schemeFor(
  systemPalettes: TonePalettes | null,
  dark: boolean,
  seed: string | null,
  useDynamic: boolean
): { scheme: MaterialScheme; palettes: PaletteSet; source: 'system' | 'seed' } {
  if (useDynamic && !seed && systemPalettes) {
    const system = palettesFromSystem(systemPalettes);
    if (system) {
      return { scheme: buildScheme(system, dark), palettes: system, source: 'system' };
    }
  }
  const seedColor = seed || DEFAULT_SEED;
  const palettes = palettesFromSeed(seedColor);
  return { scheme: buildScheme(palettes, dark), palettes, source: 'seed' };
}

export const TONE_LABELS = TONES;
