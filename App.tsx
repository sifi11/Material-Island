import {
  MaterialSymbols_400Regular,
  MaterialSymbols_400Regular_Filled,
} from '@expo-google-fonts/material-symbols';
import { RobotoFlex_400Regular } from '@expo-google-fonts/roboto-flex';
import { useFonts } from 'expo-font';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import * as SystemUI from 'expo-system-ui';
import React, { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import { Background } from './src/components/Background';
import { BottomNav } from './src/components/BottomNav';
import { MockStatusBar } from './src/components/MockStatusBar';
import { Toast } from './src/components/Toast';
import { useSystemBridges } from './src/hooks/useSystemBridges';
import { useTopInset } from './src/hooks/useTopInset';
import { DynamicIsland } from './src/island/DynamicIsland';
import { IslandScreen } from './src/screens/IslandScreen';
import { SettingsScreen } from './src/screens/SettingsScreen';
import { SetupScreen } from './src/screens/SetupScreen';
import { useSettings } from './src/state/settings';
import { useUI } from './src/state/ui';
import { ThemeProvider, useTheme } from './src/theme/ThemeProvider';

void SplashScreen.preventAutoHideAsync();

function Root() {
  const { scheme } = useTheme();
  const topInset = useTopInset();
  const insets = useSafeAreaInsets();
  const tab = useUI((state) => state.tab);
  const mockStatusBar = useSettings((state) => state.mockStatusBar);

  useSystemBridges();

  useEffect(() => {
    void SystemUI.setBackgroundColorAsync(scheme.background);
  }, [scheme.background]);

  return (
    <View style={[styles.root, { backgroundColor: scheme.background }]}>
      <StatusBar hidden />
      <Background />
      {mockStatusBar ? <MockStatusBar topInset={topInset} /> : null}

      <View style={styles.screen}>
        {tab === 'island' ? <IslandScreen /> : null}
        {tab === 'settings' ? <SettingsScreen /> : null}
        {tab === 'setup' ? <SetupScreen /> : null}
      </View>

      <DynamicIsland topInset={topInset} />
      <BottomNav bottomInset={insets.bottom} />
      <Toast bottom={insets.bottom + 92} />
    </View>
  );
}

export default function App() {
  const [fontsLoaded, fontError] = useFonts({
    MaterialSymbols: MaterialSymbols_400Regular,
    MaterialSymbolsFilled: MaterialSymbols_400Regular_Filled,
    RobotoFlex: RobotoFlex_400Regular,
  });
  const hydrated = useSettings((state) => state.hydrated);

  useEffect(() => {
    if ((fontsLoaded || fontError) && hydrated) {
      void SplashScreen.hideAsync();
    }
  }, [fontsLoaded, fontError, hydrated]);

  if ((!fontsLoaded && !fontError) || !hydrated) {
    return null;
  }

  return (
    <GestureHandlerRootView style={styles.root}>
      <SafeAreaProvider>
        <ThemeProvider>
          <Root />
        </ThemeProvider>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
  },
  screen: {
    flex: 1,
  },
});
