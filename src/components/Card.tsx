import React from 'react';
import { Pressable, StyleProp, StyleSheet, View, ViewStyle } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';

type Props = {
  children: React.ReactNode;
  style?: StyleProp<ViewStyle>;
  onPress?: () => void;
  tone?: 'low' | 'container' | 'high' | 'highest';
  padded?: boolean;
  border?: boolean;
};

export function Card({
  children,
  style,
  onPress,
  tone = 'low',
  padded = true,
  border = true,
}: Props) {
  const { scheme } = useTheme();
  const background =
    tone === 'highest'
      ? scheme.surfaceContainerHighest
      : tone === 'high'
        ? scheme.surfaceContainerHigh
        : tone === 'container'
          ? scheme.surfaceContainer
          : scheme.surfaceContainerLow;

  const content = (
    <View
      style={[
        styles.base,
        {
          backgroundColor: background,
          borderColor: border ? withAlpha(scheme.outlineVariant, 0.55) : 'transparent',
          padding: padded ? 18 : 0,
        },
        style,
      ]}
    >
      {children}
    </View>
  );

  if (!onPress) return content;

  return (
    <Pressable
      onPress={onPress}
      android_ripple={{ color: withAlpha(scheme.primary, 0.12) }}
      style={({ pressed }) => [{ opacity: pressed ? 0.92 : 1, borderRadius: 24 }]}
    >
      {content}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  base: {
    borderRadius: 24,
    borderWidth: StyleSheet.hairlineWidth,
    overflow: 'hidden',
  },
});
