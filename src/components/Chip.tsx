import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { haptic } from '../utils/haptics';
import { Icon } from './Icon';

type Props = {
  label: string;
  selected?: boolean;
  icon?: string;
  onPress?: () => void;
  dotColor?: string;
};

export function Chip({ label, selected, icon, onPress, dotColor }: Props) {
  const { scheme } = useTheme();
  return (
    <Pressable
      onPress={() => {
        haptic('selection');
        onPress?.();
      }}
      android_ripple={{ color: withAlpha(scheme.primary, 0.12) }}
      style={[
        styles.chip,
        {
          backgroundColor: selected ? scheme.secondaryContainer : 'transparent',
          borderColor: selected ? 'transparent' : withAlpha(scheme.outline, 0.5),
        },
      ]}
    >
      {dotColor ? (
        <View style={[styles.dot, { backgroundColor: dotColor }]} />
      ) : icon ? (
        <Icon
          name={icon}
          size={16}
          color={selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant}
        />
      ) : null}
      <Text
        style={[
          type.labelMedium,
          { color: selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  chip: {
    height: 34,
    paddingHorizontal: 12,
    borderRadius: 10,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  dot: {
    width: 14,
    height: 14,
    borderRadius: 7,
  },
});
