import { create } from 'zustand';

export type Tab = 'island' | 'settings' | 'setup';
export type PreviewKind = 'music' | 'timer' | 'notification' | 'charging' | 'idle' | null;

type ToastState = {
  message: string;
  icon?: string;
  id: number;
} | null;

type UIState = {
  tab: Tab;
  setTab: (tab: Tab) => void;
  islandExpanded: boolean;
  setIslandExpanded: (value: boolean) => void;
  preview: PreviewKind;
  setPreview: (preview: PreviewKind) => void;
  toast: ToastState;
  showToast: (message: string, icon?: string) => void;
  clearToast: () => void;
};

let toastId = 0;

export const useUI = create<UIState>((set) => ({
  tab: 'island',
  setTab: (tab) => set({ tab, preview: null }),
  islandExpanded: false,
  setIslandExpanded: (value) => set({ islandExpanded: value }),
  preview: null,
  setPreview: (preview) => set({ preview }),
  toast: null,
  showToast: (message, icon) => {
    toastId += 1;
    set({ toast: { message, icon, id: toastId } });
    const current = toastId;
    setTimeout(() => {
      if (useUI.getState().toast?.id === current) {
        set({ toast: null });
      }
    }, 2600);
  },
  clearToast: () => set({ toast: null }),
}));
