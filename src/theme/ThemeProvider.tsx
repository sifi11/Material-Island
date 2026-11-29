import React, { createContext, useContext, useMemo } from 'react';
import { useColorScheme } from 'react-native';
import { MaterialYou, type TonePalettes } from '../../modules/material-you';
import { useSettings } from '../state/settings';
import { schemeFor, type MaterialScheme, type PaletteSet } from './color';

type ThemeValue = {
  scheme: MaterialScheme;
  palettes: PaletteSet;
  dark: boolean;
  source: 'system' | 'seed';
};

const ThemeContext = createContext<ThemeValue | null>(null);

function readSystemPalettes(): TonePalettes | null {
  try {
    return MaterialYou?.getPalettes() ?? null;
  } catch {
    return null;
  }
}

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const systemScheme = useColorScheme();
  const themeMode = useSettings((state) => state.themeMode);
  const seedColor = useSettings((state) => state.seedColor);
  const useDynamicColor = useSettings((state) => state.useDynamicColor);

  const systemPalettes = useMemo(readSystemPalettes, []);
  const dark = themeMode === 'system' ? systemScheme === 'dark' : themeMode === 'dark';

  const value = useMemo(() => {
    const { scheme, palettes, source } = schemeFor(systemPalettes, dark, seedColor, useDynamicColor);
    return { scheme, palettes, dark, source };
  }, [systemPalettes, dark, seedColor, useDynamicColor]);

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useTheme(): ThemeValue {
  const value = useContext(ThemeContext);
  if (!value) {
    throw new Error('useTheme must be used inside ThemeProvider');
  }
  return value;
}
