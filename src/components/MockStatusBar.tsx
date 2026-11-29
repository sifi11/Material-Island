import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { useActivity } from '../state/activity';
import { useTheme } from '../theme/ThemeProvider';
import { useNow } from '../hooks/useNow';
import { Icon } from './Icon';
import { formatClock } from '../utils/time';

type Props = {
  topInset: number;
};

function batteryIcon(level: number, state: number): string {
  if (state === 2) return 'battery_charging_full';
  if (state === 3) return 'battery_full';
  if (level < 0) return 'battery_5_bar';
  if (level >= 0.95) return 'battery_full';
  if (level >= 0.8) return 'battery_6_bar';
  if (level >= 0.65) return 'battery_5_bar';
  if (level >= 0.5) return 'battery_4_bar';
  if (level >= 0.35) return 'battery_3_bar';
  if (level >= 0.2) return 'battery_2_bar';
  return 'battery_1_bar';
}

export function MockStatusBar({ topInset }: Props) {
  const { scheme } = useTheme();
  const now = useNow(15000);
  const battery = useActivity((state) => state.battery);
  const color = scheme.onSurfaceVariant;

  return (
    <View style={[styles.row, { top: topInset + 6 }]} pointerEvents="none">
      <Text style={[styles.time, { color }]}>{formatClock(now)}</Text>
      <View style={styles.icons}>
        <Icon name="signal_cellular_alt" size={17} color={color} />
        <Icon name="wifi" size={17} color={color} />
        <Icon name={batteryIcon(battery.level, battery.state)} size={19} color={color} />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    position: 'absolute',
    left: 0,
    right: 0,
    height: 24,
    paddingHorizontal: 22,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    zIndex: 5,
  },
  time: {
    fontSize: 14,
    fontWeight: '600',
    letterSpacing: 0.2,
  },
  icons: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
});
