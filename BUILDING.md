# Building Magpie for Android from Source

This guide explains how to reproduce a complete Magpie for Android build on Linux or macOS, including the Go gateway core (`libmagpie.so`), Bun plugin runtime (`libbun.so`), `frpc` tunnel client (`libfrpc.so`), and Android APK.

## 1. Prerequisites

- **JDK**: 17 (Temurin / OpenJDK 17)
- **Go**: >= 1.26 (required by the pinned upstream core)
- **Android SDK**: `compileSdk = 36`, `build-tools;36.0.0`, `platform-tools`
- **CLI Tools**: `git`, `curl`, `unzip`, `sha256sum`

You can verify (or bootstrap) the required toolchain using the helper script:

```bash
chmod +x gradlew scripts/*.sh
./scripts/setup-toolchain.sh
```

> If `ANDROID_HOME` / `ANDROID_SDK_ROOT` is not set in your environment, create `local.properties` (ignored by Git) in the repository root:
> ```properties
> sdk.dir=/path/to/your/android-sdk
> ```

## 2. Build Upstream Core & Fetch Bun Runtime

`scripts/build-core.sh` fetches the pinned upstream `yetone/magpie` commit, applies `patches/*.patch` (local CORS support and cross-platform official reasoning efforts), cross-compiles `android/arm64` to `app/src/main/jniLibs/arm64-v8a/libmagpie.so`, syncs `THIRD_PARTY_NOTICES` and brand icons, and downloads & SHA-256 verifies the official Bun 1.4.2 Android arm64 binary as `libbun.so`:

```bash
./scripts/build-core.sh
```

To also build the `x86_64` ABI for emulators:

```bash
INCLUDE_X86_64=1 ./scripts/build-core.sh
```

## 3. Build Bundled `frpc`

`scripts/build-frpc.sh` fetches the pinned `fatedier/frp` release (`v0.72.1`), injects an Android-only pure-Go DNS resolver initializer (`cmd/frpc/android_dns_init.go`), and outputs `app/src/main/jniLibs/arm64-v8a/libfrpc.so`:

```bash
./scripts/build-frpc.sh
```

## 4. Run Tests & Assemble APK

```bash
# Run all JVM unit tests
./gradlew :app:testDebugUnitTest

# Assemble Debug APK (outputs app/build/outputs/apk/debug/Magpie_v*-debug.apk)
./gradlew :app:assembleDebug

# Optional: Assemble Release APK (configure signing in Gradle first)
./gradlew :app:assembleRelease
```

APK filenames automatically match `versionName` (e.g., `Magpie_v0.9.1-debug.apk`), and the packaging task cleans older APK files in the same output directory.

## 5. Why Native `.so` Binaries Are Not Committed to Git

`libmagpie.so`, `libbun.so`, and `libfrpc.so` total over 220 MB (with a single binary exceeding GitHub's 100 MB file size limit). All native binaries are reproducibly built or verified by `scripts/build-core.sh` and `scripts/build-frpc.sh` using pinned commits/tags and SHA-256 checksums.
