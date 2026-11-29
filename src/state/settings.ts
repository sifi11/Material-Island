import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import { MaterialYou } from '../../modules/material-you';
import type { IslandShape, SizePreset } from '../island/config';
import { SIZE_PRESETS } from '../island/config';

export type ThemeMode = 'system' | 'light' | 'dark';

export type SettingsState = {
  hydrated: boolean;
  themeMode: ThemeMode;
  useDynamicColor: boolean;
  seedColor: string | null;

  sizePreset: SizePreset;
  shape: IslandShape;
  compactWidth: number;
  compactHeight: number;
  expandedWidth: number;
  cornerScale: number;
  topOffset: number;

  animationDamping: number;
  animationStiffness: number;
  haptics: boolean;
  glow: boolean;

  showMusic: boolean;
  showNotifications: boolean;
  showTimers: boolean;
  showBattery: boolean;
  showCharging: boolean;
  notificationDuration: number;
  autoExpandOnNotification: boolean;

  samsungHideMedia: boolean;
  mockStatusBar: boolean;

  setHydrated: (value: boolean) => void;
  update: (patch: Partial<Omit<SettingsState, 'update' | 'reset' | 'applySizePreset' | 'setHydrated'>>) => void;
  applySizePreset: (preset: SizePreset) => void;
  setSamsungHideMedia: (value: boolean) => void;
  reset: () => void;
};

const DEFAULTS = {
  themeMode: 'system' as ThemeMode,
  useDynamicColor: true,
  seedColor: null as string | null,
  sizePreset: 'regular' as SizePreset,
  shape: 'pill' as IslandShape,
  compactWidth: SIZE_PRESETS.regular.compactWidth,
  compactHeight: SIZE_PRESETS.regular.compactHeight,
  expandedWidth: SIZE_PRESETS.regular.expandedWidth,
  cornerScale: 1,
  topOffset: 6,
  animationDamping: 18,
  animationStiffness: 240,
  haptics: true,
  glow: true,
  showMusic: true,
  showNotifications: true,
  showTimers: true,
  showBattery: true,
  showCharging: true,
  notificationDuration: 6500,
  autoExpandOnNotification: true,
  samsungHideMedia: false,
  mockStatusBar: true,
};

export const useSettings = create<SettingsState>()(
  persist(
    (set, get) => ({
      ...DEFAULTS,
      hydrated: false,

      setHydrated: (value) => set({ hydrated: value }),

      update: (patch) => set(patch),

      applySizePreset: (preset) => {
        const config = SIZE_PRESETS[preset];
        set({
          sizePreset: preset,
          compactWidth: config.compactWidth,
          compactHeight: config.compactHeight,
          expandedWidth: config.expandedWidth,
        });
      },

      setSamsungHideMedia: (value) => {
        set({ samsungHideMedia: value });
        try {
          MaterialYou?.setHideMediaNotification(value);
        } catch {
          // Native module is unavailable in Expo Go / web.
        }
      },

      reset: () => {
        set({ ...DEFAULTS });
        try {
          MaterialYou?.setHideMediaNotification(false);
        } catch {
          // ignore
        }
      },
    }),
    {
      name: 'material-island-settings',
      version: 1,
      storage: createJSONStorage(() => AsyncStorage),
      partialize: (state) => {
        const { hydrated, update, reset, applySizePreset, setHydrated, setSamsungHideMedia, ...rest } = state;
        return rest;
      },
      onRehydrateStorage: () => (state) => {
        state?.setHydrated(true);
        if (!state) {
          useSettings.setState({ hydrated: true });
        }
      },
    }
  )
);

/** Convenience selector for a single persisted value. */
export const useSetting = <K extends keyof SettingsState>(key: K): SettingsState[K] =>
  useSettings((state) => state[key]);

export function currentSettings(): SettingsState {
  return useSettings.getState();
}

export function isChargingState(state: number): boolean {
  return state === 2 || state === 3 || state === 4;
}

export { DEFAULTS as SETTINGS_DEFAULTS };
