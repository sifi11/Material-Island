import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { type } from '../theme/typography';

type Props = {
  title: string;
  subtitle?: string;
  trailing?: React.ReactNode;
};

export function SectionHeader({ title, subtitle, trailing }: Props) {
  const { scheme } = useTheme();
  return (
    <View style={styles.row}>
      <View style={styles.text}>
        <Text style={[type.titleMedium, { color: scheme.onSurface }]}>{title}</Text>
        {subtitle ? (
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2 }]}>
            {subtitle}
          </Text>
        ) : null}
      </View>
      {trailing}
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    justifyContent: 'space-between',
    paddingHorizontal: 4,
    marginBottom: 10,
    gap: 12,
  },
  text: {
    flex: 1,
  },
});
