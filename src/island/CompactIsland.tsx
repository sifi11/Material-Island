import React, { useEffect } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withRepeat,
  withTiming,
} from 'react-native-reanimated';
import { useTheme } from '../theme/ThemeProvider';
import { type } from '../theme/typography';
import type { IslandItem } from './useIslandModel';
import { Artwork } from '../components/Artwork';
import { Equalizer } from '../components/Equalizer';
import { Icon } from '../components/Icon';
import { ProgressRing } from '../components/ProgressRing';
import { MarqueeText } from '../components/MarqueeText';
import { formatBattery, formatDuration, formatRelative } from '../utils/time';

function PulseDot({ color, size = 8 }: { color: string; size?: number }) {
  const scale = useSharedValue(0.8);
  useEffect(() => {
    scale.value = withRepeat(withTiming(1.25, { duration: 1200 }), -1, true);
  }, [scale]);
  const style = useAnimatedStyle(() => ({
    transform: [{ scale: scale.value }],
    opacity: 0.55 + (scale.value - 0.8) * 1.4,
  }));
  return (
    <Animated.View
      style={[
        { width: size, height: size, borderRadius: size / 2, backgroundColor: color },
        style,
      ]}
    />
  );
}

type Props = {
  item: IslandItem;
  now: number;
  height: number;
  compactWidth: number;
  twoUp: boolean;
};

export function CompactIsland({ item, now, height, compactWidth, twoUp }: Props) {
  const { scheme } = useTheme();
  const island = scheme.island;
  const artSize = Math.min(30, height - 14);

  const content = (() => {
    switch (item.kind) {
      case 'music': {
        const media = item.media;
        return (
          <View style={styles.row}>
            <Artwork artwork={media.artwork} size={artSize} radius={artSize * 0.32} />
            <View style={styles.eq}>
              <Equalizer
                playing={media.isPlaying}
                color={island.accent}
                height={Math.min(16, height * 0.36)}
                width={2.6}
                bars={4}
              />
            </View>
            <MarqueeText
              style={[
                type.titleSmall,
                { color: island.text, fontSize: twoUp ? 12.5 : 13.5, fontWeight: '600' },
              ]}
            >
              {media.title}
            </MarqueeText>
            {!media.isPlaying ? (
              <Icon name="pause" size={14} color={island.muted} />
            ) : null}
          </View>
        );
      }
      case 'timer': {
        const timer = item.timers[0];
        const remaining = timer.running
          ? Math.max(0, (timer.endAt ?? now) - now)
          : timer.remainingMs;
        const finished = !timer.running && timer.finishedAt !== null;
        const progress = timer.durationMs > 0 ? 1 - remaining / timer.durationMs : 0;
        return (
          <View style={styles.row}>
            <ProgressRing
              size={Math.min(28, height - 12)}
              strokeWidth={2.4}
              progress={finished ? 1 : Math.max(0.02, progress)}
              color={finished ? scheme.success : island.accent}
              trackColor={island.track}
            >
              <Icon
                name={finished ? 'check' : 'timer'}
                size={13}
                color={finished ? scheme.success : island.accent}
              />
            </ProgressRing>
            <View style={styles.timerText}>
              <Text
                style={[
                  type.numeralSmall,
                  { color: island.text, fontSize: twoUp ? 14 : 15.5 },
                ]}
              >
                {finished ? 'Done' : formatDuration(remaining)}
              </Text>
              {!twoUp ? (
                <Text
                  numberOfLines={1}
                  style={[type.labelSmall, { color: island.muted, fontSize: 9, letterSpacing: 0.5 }]}
                >
                  {timer.label.toUpperCase()}
                </Text>
              ) : null}
            </View>
          </View>
        );
      }
      case 'notification': {
        return (
          <View style={styles.row}>
            {item.notification.icon ? (
              <Artwork artwork={item.notification.icon} size={artSize} radius={8} />
            ) : (
              <View
                style={[
                  styles.notifIcon,
                  {
                    width: artSize,
                    height: artSize,
                    borderRadius: 8,
                    backgroundColor: island.accentContainer,
                  },
                ]}
              >
                <Icon name="notifications" size={16} color={island.onAccentContainer} filled />
              </View>
            )}
            <View style={styles.notifText}>
              <Text
                numberOfLines={1}
                style={[
                  type.labelSmall,
                  { color: island.muted, fontSize: 9, letterSpacing: 0.6 },
                ]}
              >
                {item.notification.appName?.toUpperCase() || 'NOTIFICATION'} ·{' '}
                {formatRelative(item.notification.receivedAt, now)}
              </Text>
              <Text
                numberOfLines={1}
                style={[type.titleSmall, { color: island.text, fontSize: 12.5, fontWeight: '600' }]}
              >
                {item.notification.title || item.notification.text}
              </Text>
            </View>
            {item.count > 1 ? (
              <View style={[styles.badge, { backgroundColor: island.accentContainer }]}>
                <Text style={[type.labelSmall, { color: island.onAccentContainer, fontSize: 10 }]}>
                  +{item.count - 1}
                </Text>
              </View>
            ) : null}
          </View>
        );
      }
      case 'battery': {
        const event = item.event;
        const label =
          event.kind === 'charging'
            ? 'Charging'
            : event.kind === 'full'
              ? 'Full'
              : event.kind === 'low'
                ? 'Battery low'
                : 'Unplugged';
        return (
          <View style={styles.row}>
            <View
              style={[
                styles.bolt,
                {
                  width: artSize,
                  height: artSize,
                  borderRadius: artSize / 2,
                  backgroundColor: island.accentContainer,
                },
              ]}
            >
              <Icon
                name={event.kind === 'unplugged' ? 'power_off' : 'bolt'}
                size={16}
                color={island.onAccentContainer}
                filled
              />
            </View>
            <View style={styles.timerText}>
              <Text style={[type.numeralSmall, { color: island.text, fontSize: 15 }]}>
                {formatBattery(event.level)}
              </Text>
              <Text
                style={[type.labelSmall, { color: island.muted, fontSize: 9, letterSpacing: 0.5 }]}
              >
                {label.toUpperCase()}
              </Text>
            </View>
          </View>
        );
      }
      case 'idle':
      default:
        return (
          <View style={[styles.row, styles.idle]}>
            <PulseDot color={island.accent} size={Math.min(8, height * 0.2)} />
            <Text
              style={[
                type.labelSmall,
                {
                  color: island.muted,
                  fontSize: 10.5,
                  letterSpacing: 1.6,
                  textTransform: 'lowercase',
                },
              ]}
            >
              island
            </Text>
          </View>
        );
    }
  })();

  return (
    <View
      style={[
        styles.wrap,
        {
          height,
          minWidth: twoUp ? 0 : compactWidth,
          paddingHorizontal: 10,
          flex: twoUp ? (item.kind === 'music' ? 1.32 : 1) : 1,
        },
      ]}
    >
      {content}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    justifyContent: 'center',
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  eq: {
    width: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  timerText: {
    justifyContent: 'center',
  },
  notifText: {
    flex: 1,
    justifyContent: 'center',
  },
  notifIcon: {
    alignItems: 'center',
    justifyContent: 'center',
  },
  badge: {
    minWidth: 22,
    height: 22,
    borderRadius: 11,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 5,
  },
  bolt: {
    alignItems: 'center',
    justifyContent: 'center',
  },
  idle: {
    justifyContent: 'center',
    gap: 7,
  },
});
