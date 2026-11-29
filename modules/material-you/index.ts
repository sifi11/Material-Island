import { NativeModule, requireOptionalNativeModule } from 'expo';
import type {
  DeviceInfo,
  MaterialYouEvents,
  MediaState,
  SystemNotification,
  TonePalettes,
} from './src/MaterialYou.types';

export type {
  DeviceInfo,
  MaterialYouEvents,
  MediaState,
  SystemNotification,
  TonePalettes,
};

declare class MaterialYouNativeModule extends NativeModule<MaterialYouEvents> {
  getPalettes(): TonePalettes;
  getDeviceInfo(): DeviceInfo;
  isNotificationListenerConnected(): boolean;
  hasNotificationAccess(): Promise<boolean>;
  openNotificationAccessSettings(): void;
  openAppSettings(): void;
  openBatteryOptimizationSettings(): void;
  openApp(packageName: string): void;
  dismissNotification(key: string): void;
  setHideMediaNotification(enabled: boolean): void;
  getHideMediaNotification(): boolean;
  getMediaState(): Promise<MediaState>;
  mediaPlayPause(): void;
  mediaNext(): void;
  mediaPrevious(): void;
  mediaSeekTo(positionMs: number): void;
  mediaStop(): void;
}

/**
 * Null in Expo Go / web / iOS. Every call site degrades to demo data so the
 * whole island remains usable without the native build.
 */
export const MaterialYou =
  requireOptionalNativeModule<MaterialYouNativeModule>('MaterialYou');
