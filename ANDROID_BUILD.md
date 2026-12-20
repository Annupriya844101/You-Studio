# Android offline DAW integration

The Android app in `android/` packages the Meat Loops browser studio and runs the upstream standard-library Python server inside the app process.

- All web assets are embedded in the APK.
- Python server binds only to `127.0.0.1:8765`.
- Runtime data is stored in app-private storage.
- Microphone permission is requested only when recording is used.
- Project/sample imports use Android's document picker.
- Project and WAV exports use Android's document-save picker.

The build workflow downloads the upstream public source at build time, packages its `prototype/` directory, and then runs the Android Gradle build.

Upstream project: https://github.com/SSSimons/Meat_loops  
Upstream license: Apache License 2.0 (preserved in the generated APK assets).

Compatibility note: upstream FLP/FSC/FST import is partial and FL Studio plug-in DLLs are not executed. Device testing is required for audio latency, AudioWorklet, microphone capture, import, save, and WAV export.
