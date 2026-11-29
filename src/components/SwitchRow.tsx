import React from 'react';
import { StyleSheet, Switch, Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { Icon } from './Icon';

type Props = {
  icon?: string;
  title: string;
  subtitle?: string;
  value: boolean;
  onValueChange: (value: boolean) => void;
  disabled?: boolean;
  last?: boolean;
};

export function SwitchRow({
  icon,
  title,
  subtitle,
  value,
  onValueChange,
  disabled,
  last,
}: Props) {
  const { scheme } = useTheme();
  return (
    <View
      style={[
        styles.row,
        !last && { borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: withAlpha(scheme.outlineVariant, 0.5) },
      ]}
    >
      {icon ? (
        <View style={[styles.iconWrap, { backgroundColor: scheme.surfaceContainerHighest }]}>
          <Icon name={icon} size={19} color={scheme.onSurfaceVariant} />
        </View>
      ) : null}
      <View style={styles.text}>
        <Text style={[type.bodyLarge, { color: scheme.onSurface }]}>{title}</Text>
        {subtitle ? (
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2 }]}>
            {subtitle}
          </Text>
        ) : null}
      </View>
      <Switch
        value={value}
        onValueChange={onValueChange}
        disabled={disabled}
        trackColor={{
          false: scheme.surfaceContainerHighest,
          true: scheme.primary,
        }}
        thumbColor={value ? scheme.onPrimary : scheme.outline}
        ios_backgroundColor={scheme.surfaceContainerHighest}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingVertical: 12,
    gap: 14,
  },
  iconWrap: {
    width: 36,
    height: 36,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  text: {
    flex: 1,
  },
});
