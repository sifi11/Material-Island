import React from 'react';
import { Pressable, StyleProp, StyleSheet, Text, View, ViewStyle } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { haptic } from '../utils/haptics';
import { Icon } from './Icon';

type ButtonProps = {
  label: string;
  icon?: string;
  onPress?: () => void;
  disabled?: boolean;
  style?: StyleProp<ViewStyle>;
};

export function FilledButton({ label, icon, onPress, disabled, style }: ButtonProps) {
  const { scheme } = useTheme();
  return (
    <Pressable
      disabled={disabled}
      onPress={() => {
        haptic('light');
        onPress?.();
      }}
      android_ripple={{ color: withAlpha(scheme.onPrimary, 0.16) }}
      style={({ pressed }) => [
        styles.button,
        {
          backgroundColor: disabled ? scheme.surfaceContainerHighest : scheme.primary,
          opacity: pressed ? 0.94 : 1,
        },
        style,
      ]}
    >
      {icon ? (
        <Icon name={icon} size={18} color={disabled ? scheme.onSurfaceVariant : scheme.onPrimary} />
      ) : null}
      <Text
        style={[
          type.labelLarge,
          { color: disabled ? scheme.onSurfaceVariant : scheme.onPrimary },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

export function TonalButton({ label, icon, onPress, disabled, style }: ButtonProps) {
  const { scheme } = useTheme();
  return (
    <Pressable
      disabled={disabled}
      onPress={() => {
        haptic('light');
        onPress?.();
      }}
      android_ripple={{ color: withAlpha(scheme.onSecondaryContainer, 0.12) }}
      style={({ pressed }) => [
        styles.button,
        {
          backgroundColor: disabled ? scheme.surfaceContainerHighest : scheme.secondaryContainer,
          opacity: pressed ? 0.94 : 1,
        },
        style,
      ]}
    >
      {icon ? (
        <Icon
          name={icon}
          size={18}
          color={disabled ? scheme.onSurfaceVariant : scheme.onSecondaryContainer}
        />
      ) : null}
      <Text
        style={[
          type.labelLarge,
          { color: disabled ? scheme.onSurfaceVariant : scheme.onSecondaryContainer },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

export function TextButton({ label, icon, onPress, disabled, style }: ButtonProps) {
  const { scheme } = useTheme();
  return (
    <Pressable
      disabled={disabled}
      onPress={() => {
        haptic('light');
        onPress?.();
      }}
      android_ripple={{ color: withAlpha(scheme.primary, 0.1), borderless: true }}
      style={({ pressed }) => [styles.textButton, { opacity: pressed ? 0.7 : 1 }, style]}
    >
      {icon ? <Icon name={icon} size={18} color={scheme.primary} /> : null}
      <Text style={[type.labelLarge, { color: scheme.primary }]}>{label}</Text>
    </Pressable>
  );
}

type IconButtonProps = {
  icon: string;
  onPress?: () => void;
  size?: number;
  iconSize?: number;
  color?: string;
  background?: string;
  filled?: boolean;
  disabled?: boolean;
  style?: StyleProp<ViewStyle>;
};

export function IconButton({
  icon,
  onPress,
  size = 40,
  iconSize = 21,
  color,
  background,
  filled,
  disabled,
  style,
}: IconButtonProps) {
  const { scheme } = useTheme();
  const tint = color ?? scheme.onSurfaceVariant;
  return (
    <Pressable
      disabled={disabled}
      onPress={() => {
        haptic('light');
        onPress?.();
      }}
      android_ripple={{
        color: withAlpha(tint, 0.12),
        borderless: true,
        radius: size / 2,
      }}
      style={({ pressed }) => [
        styles.iconButton,
        {
          width: size,
          height: size,
          borderRadius: size / 2,
          backgroundColor: background ?? 'transparent',
          opacity: pressed || disabled ? 0.6 : 1,
        },
        style,
      ]}
    >
      <Icon name={icon} size={iconSize} color={tint} filled={filled} />
    </Pressable>
  );
}

export function PlayButton({
  playing,
  onPress,
  size = 46,
}: {
  playing: boolean;
  onPress?: () => void;
  size?: number;
}) {
  const { scheme } = useTheme();
  return (
    <Pressable
      onPress={() => {
        haptic('medium');
        onPress?.();
      }}
      android_ripple={{ color: withAlpha(scheme.onPrimary, 0.2), borderless: true, radius: size / 2 }}
      style={({ pressed }) => [
        {
          width: size,
          height: size,
          borderRadius: size / 2,
          backgroundColor: scheme.primary,
          alignItems: 'center',
          justifyContent: 'center',
          opacity: pressed ? 0.9 : 1,
        },
      ]}
    >
      <Icon
        name={playing ? 'pause' : 'play_arrow'}
        size={size * 0.54}
        color={scheme.onPrimary}
        filled
      />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: {
    height: 42,
    borderRadius: 21,
    paddingHorizontal: 20,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    overflow: 'hidden',
  },
  textButton: {
    height: 40,
    paddingHorizontal: 12,
    borderRadius: 20,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
  },
  iconButton: {
    alignItems: 'center',
    justifyContent: 'center',
    overflow: 'hidden',
  },
});
