import type { MediaState } from '../../modules/material-you';
import { useActivity, type DemoMedia } from '../state/activity';
import { useSettings } from '../state/settings';

export type LiveMedia = {
  source: 'system' | 'demo';
  packageName: string;
  appName: string;
  title: string;
  artist: string;
  album: string;
  artwork: string | null;
  isPlaying: boolean;
  isBuffering: boolean;
  position: number;
  duration: number;
  canPlayPause: boolean;
  canSkipNext: boolean;
  canSkipPrevious: boolean;
  canSeek: boolean;
  updatedAt: number;
};

function positionFromSystem(media: MediaState, now: number): number {
  const base = media.position ?? 0;
  if (!media.isPlaying || !media.updatedAt) return base;
  const elapsed = Math.max(0, now - media.updatedAt);
  const speed = media.speed && media.speed > 0 ? media.speed : 1;
  const next = base + elapsed * speed;
  return media.duration && media.duration > 0
    ? Math.min(media.duration, next)
    : next;
}

function positionFromDemo(demo: DemoMedia, now: number): number {
  if (!demo.isPlaying) return demo.position;
  return Math.min(demo.duration, demo.position + Math.max(0, now - demo.updatedAt));
}

export function useLiveMedia(now: number): LiveMedia | null {
  const systemMedia = useActivity((state) => state.systemMedia);
  const demo = useActivity((state) => state.demo);
  const showMusic = useSettings((state) => state.showMusic);

  if (!showMusic) return null;

  if (systemMedia?.hasMedia) {
    return {
      source: 'system',
      packageName: systemMedia.packageName ?? '',
      appName: systemMedia.appName ?? '',
      title: systemMedia.title ?? 'Unknown track',
      artist: systemMedia.artist ?? '',
      album: systemMedia.album ?? '',
      artwork: systemMedia.artwork ?? null,
      isPlaying: Boolean(systemMedia.isPlaying),
      isBuffering: Boolean(systemMedia.isBuffering),
      position: positionFromSystem(systemMedia, now),
      duration: systemMedia.duration ?? 0,
      canPlayPause: systemMedia.canPlayPause ?? true,
      canSkipNext: Boolean(systemMedia.canSkipNext),
      canSkipPrevious: Boolean(systemMedia.canSkipPrevious),
      canSeek: Boolean(systemMedia.canSeek),
      updatedAt: systemMedia.updatedAt ?? 0,
    };
  }

  if (demo) {
    return {
      source: 'demo',
      packageName: '',
      appName: 'Material Island',
      title: demo.title,
      artist: demo.artist,
      album: demo.album,
      artwork: null,
      isPlaying: demo.isPlaying,
      isBuffering: false,
      position: positionFromDemo(demo, now),
      duration: demo.duration,
      canPlayPause: true,
      canSkipNext: true,
      canSkipPrevious: true,
      canSeek: true,
      updatedAt: demo.updatedAt,
    };
  }

  return null;
}
