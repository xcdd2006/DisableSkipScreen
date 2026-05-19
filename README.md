# Enable Screenshot

A lightweight Xposed module to enable screenshots in apps that normally wouldn't allow it.

## Features

- **Global Effect**: Works on any app you select
- **Single Hook Point**: Hooks `SurfaceControl.Transaction.setSkipScreenshot()` only
- **User Freedom**: Choose which apps to enable screenshot for

## Supported Android Versions

- Android 12 (API 31) and above

## Requirements

- LSPosed Framework (official versions only)
- Root access

## Usage

1. Install the module
2. Enable it in LSPosed Manager
3. **Select any apps** you want to enable screenshot for
4. Reboot your device

## How It Works

The module intercepts `SurfaceControl.Transaction.setSkipScreenshot()` method:

```java
// Core implementation
hook(method).intercept(chain -> {
    var args = chain.getArgs().toArray();
    args[1] = false;  // Force allow screenshot
    return chain.proceed(args);
});
```

## Configuration

- **No Recommended Apps**: This module has no predefined recommended scope
- **User Choice**: You can select any app in LSPosed Manager
- **Dynamic Scope**: `staticScope=false` allows per-app selection

## Build

```bash
./gradlew assembleDebug
# or
./gradlew assembleRelease
```

## License
GPL-3.0 license
