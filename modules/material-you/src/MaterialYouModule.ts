import { NativeModule, requireNativeModule } from 'expo';

declare class MaterialYouModule extends NativeModule<{}> {}

export default requireNativeModule<MaterialYouModule>('MaterialYou');
