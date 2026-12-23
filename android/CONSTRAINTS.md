# Android constraints

## Why these tools

- detekt 1.23.8 with Compose rules 0.4.23: runs on both modules of this Kotlin 2.5.0 build with no version pinning, and reports planted findings in each.
- Compile SDK 37.1 with Compose BOM 2026.12.00: the Android Gradle Plugin takes it, and the debug build and Lint pass. targetSdk stays 37.
