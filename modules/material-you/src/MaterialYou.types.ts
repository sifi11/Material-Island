export type TonePalettes = {
  dynamic: boolean;
  sdkInt: number;
  tones?: number[];
  accent1?: string[];
  accent2?: string[];
  accent3?: string[];
  neutral1?: string[];
  neutral2?: string[];
  seed?: string | null;
};

export type DeviceInfo = {
  manufacturer: string;
  brand: string;
  model: string;
  sdkInt: number;
  release: string;
};

export type MediaState = {
  hasMedia: boolean;
  packageName?: string;
  appName?: string;
  title?: string;
  artist?: string;
  album?: string;
  artwork?: string | null;
  isPlaying?: boolean;
  isBuffering?: boolean;
  playbackState?: string;
  position?: number;
  duration?: number;
  speed?: number;
  canPlayPause?: boolean;
  canSkipNext?: boolean;
  canSkipPrevious?: boolean;
  canSeek?: boolean;
  updatedAt?: number;
};

export type SystemNotification = {
  key: string;
  packageName: string;
  appName: string;
  title: string;
  text: string;
  subText?: string;
  time: number;
  category?: string;
  channelId?: string;
  isOngoing?: boolean;
  isClearable?: boolean;
  priority?: number;
  number?: number;
  color?: string;
  icon?: string | null;
};

export type MaterialYouEvents = {
  onMediaChanged: (payload: MediaState) => void;
  onNotificationPosted: (payload: SystemNotification) => void;
  onNotificationRemoved: (payload: { key: string }) => void;
  onListenerStateChanged: (payload: { connected: boolean }) => void;
};
