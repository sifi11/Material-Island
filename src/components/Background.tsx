import React from 'react';
import { StyleSheet, View } from 'react-native';
import Svg, { Defs, RadialGradient, Rect, Stop } from 'react-native-svg';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';

/**
 * A Material You "wallpaper": tonal surface with soft radial color blooms
 * pulled from the dynamic palette.
 */
export function Background() {
  const { scheme, dark } = useTheme();
  const primaryAlpha = dark ? 0.3 : 0.24;
  const tertiaryAlpha = dark ? 0.2 : 0.18;
  const secondaryAlpha = dark ? 0.14 : 0.16;

  return (
    <View style={StyleSheet.absoluteFill} pointerEvents="none">
      <Svg width="100%" height="100%">
        <Defs>
          <RadialGradient id="bloomA" cx="8%" cy="4%" r="78%">
            <Stop offset="0%" stopColor={scheme.primary} stopOpacity={primaryAlpha} />
            <Stop offset="55%" stopColor={scheme.primary} stopOpacity={primaryAlpha * 0.35} />
            <Stop offset="100%" stopColor={scheme.primary} stopOpacity={0} />
          </RadialGradient>
          <RadialGradient id="bloomB" cx="96%" cy="18%" r="70%">
            <Stop offset="0%" stopColor={scheme.tertiary} stopOpacity={tertiaryAlpha} />
            <Stop offset="60%" stopColor={scheme.tertiary} stopOpacity={tertiaryAlpha * 0.3} />
            <Stop offset="100%" stopColor={scheme.tertiary} stopOpacity={0} />
          </RadialGradient>
          <RadialGradient id="bloomC" cx="40%" cy="104%" r="85%">
            <Stop offset="0%" stopColor={scheme.secondary} stopOpacity={secondaryAlpha} />
            <Stop offset="55%" stopColor={scheme.secondary} stopOpacity={secondaryAlpha * 0.25} />
            <Stop offset="100%" stopColor={scheme.secondary} stopOpacity={0} />
          </RadialGradient>
        </Defs>
        <Rect x="0" y="0" width="100%" height="100%" fill={scheme.background} />
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#bloomA)" />
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#bloomB)" />
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#bloomC)" />
      </Svg>
      <View
        style={[
          StyleSheet.absoluteFill,
          {
            backgroundColor: withAlpha(scheme.background, 0.05),
          },
        ]}
      />
    </View>
  );
}
