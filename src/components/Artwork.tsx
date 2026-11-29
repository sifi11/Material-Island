import { LinearGradient } from 'expo-linear-gradient';
import React from 'react';
import { Image, StyleSheet, View } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { Icon } from './Icon';

type Props = {
  artwork?: string | null;
  size: number;
  radius?: number;
  iconSize?: number;
};

export function Artwork({ artwork, size, radius, iconSize }: Props) {
  const { scheme } = useTheme();
  const corner = radius ?? Math.round(size * 0.28);

  if (artwork) {
    return (
      <Image
        source={{ uri: artwork }}
        style={{ width: size, height: size, borderRadius: corner }}
      />
    );
  }

  return (
    <LinearGradient
      colors={[scheme.primaryContainer, scheme.tertiaryContainer, scheme.secondaryContainer]}
      start={{ x: 0, y: 0 }}
      end={{ x: 1, y: 1 }}
      style={{
        width: size,
        height: size,
        borderRadius: corner,
        overflow: 'hidden',
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <View
        style={{
          position: 'absolute',
          width: size * 0.9,
          height: size * 0.9,
          borderRadius: size * 0.45,
          backgroundColor: withAlpha(scheme.primary, 0.25),
          top: -size * 0.3,
          left: -size * 0.2,
        }}
      />
      <View
        style={{
          position: 'absolute',
          width: size * 0.6,
          height: size * 0.6,
          borderRadius: size * 0.3,
          backgroundColor: withAlpha(scheme.onPrimaryContainer, 0.16),
          bottom: -size * 0.16,
          right: -size * 0.12,
        }}
      />
      <Icon
        name="graphic_eq"
        size={iconSize ?? size * 0.42}
        color={scheme.onPrimaryContainer}
        filled
      />
    </LinearGradient>
  );
}
