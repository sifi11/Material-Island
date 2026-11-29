import { registerWebModule, NativeModule } from 'expo';

// MaterialYouModule is not available on the web platform.
class MaterialYouModule extends NativeModule<{}> {}

export default registerWebModule(MaterialYouModule, 'MaterialYouModule');
