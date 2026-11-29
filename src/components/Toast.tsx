import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Animated, { FadeInDown, FadeOutDown } from 'react-native-reanimated';
import { useUI } from '../state/ui';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { Icon } from './Icon';

export function Toast({ bottom }: { bottom: number }) {
  const { scheme } = useTheme();
  const toast = useUI((state) => state.toast);
  if (!toast) return null;

  return (
    <Animated.View
      entering={FadeInDown.duration(220)}
      exiting={FadeOutDown.duration(160)}
      style={[
        styles.wrap,
        {
          bottom,
          backgroundColor: scheme.surfaceContainerHighest,
          borderColor: withAlpha(scheme.outlineVariant, 0.6),
        },
      ]}
      pointerEvents="none"
    >
      <Icon name={toast.icon ?? 'check_circle'} size={18} color={scheme.primary} filled />
      <Text style={[type.bodyMedium, { color: scheme.onSurface, flexShrink: 1 }]}>
        {toast.message}
      </Text>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    position: 'absolute',
    alignSelf: 'center',
    maxWidth: '86%',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingHorizontal: 16,
    paddingVertical: 11,
    borderRadius: 16,
    borderWidth: StyleSheet.hairlineWidth,
    zIndex: 80,
  },
});
