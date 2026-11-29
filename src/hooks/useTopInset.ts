import { StatusBar } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

/**
 * With the system status bar hidden, Android often reports a zero top inset.
 * The mock iOS-style status bar still needs room, so fall back to the real
 * status bar height (or a sensible minimum).
 */
export function useTopInset(): number {
  const insets = useSafeAreaInsets();
  return Math.max(insets.top, StatusBar.currentHeight ?? 0, 26);
}
