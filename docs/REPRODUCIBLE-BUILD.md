# Reproducible Build

How to build a commit and compare its code with a published build. The commit and the dex SHA-256 of each module are in the notes of each [release](https://github.com/devdevaneios/deadly-loudmouth-dice/releases).

The release build is not obfuscated (`-dontobfuscate`). What can be compared is the dex code inside the bundle of a given commit. The files Google Play delivers are signed and split by Play, so they are not byte-for-byte what is built here.

## Toolchain

| Component | Version | Source of truth |
|-----------|---------|-----------------|
| JDK | 21 | `gradle/gradle-daemon-jvm.properties` (`toolchainVersion`) |
| Gradle | 9.6.1 | `gradle/wrapper/gradle-wrapper.properties` (`distributionUrl`) |
| Android Gradle Plugin | 9.4.1 | `gradle/libs.versions.toml` (`agp`) |
| Kotlin | 2.2.10 | `gradle/libs.versions.toml` (`kotlin`) |
| compileSdk | 36, minor API level 1 | `app/build.gradle.kts`, `phone/build.gradle.kts`, `core/build.gradle.kts` |
| Android SDK Build-Tools | the project pins none; 36.0.0 was used here | installed SDK |

## Recipe without a signing key

Works in a fresh clone, with `ANDROID_HOME` pointing at the Android SDK:

```bash
git checkout <commit>
./gradlew :app:packageReleaseBundle :phone:packageReleaseBundle
```

The two unsigned bundles are:

- `app/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab` (Wear OS)
- `phone/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab` (phone)

Their dex is identical to the dex of the signed bundles of the same commit. The dex files are under `base/dex/` inside each bundle. To get the hash of one module:

```bash
unzip -p app/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab 'base/dex/classes*.dex' | sha256sum
```

Compare this hash, not the whole file: some labels written by the build tools differ between folders. The [CI](https://github.com/devdevaneios/deadly-loudmouth-dice/actions/workflows/ci.yml) prints it for every commit, from a GitHub machine; for 2.0 it is equal to the one from the maintainer's computer.

## Signed recipe (owner only)

```bash
./gradlew clean bundleRelease
```

It needs the owner's `keystore.properties` (not in git) and fails at the signing check without it. The signed bundles are `app/build/outputs/bundle/release/app-release.aab` and `phone/build/outputs/bundle/release/phone-release.aab`.

## Builds signed with another key

An app signed with another key cannot be installed over the one from Play, and does not sync with it: the Data Layer only connects apps with the same package and the same signature. To test sync, both devices need builds signed with the same key.

## Verification

`scripts/verify-reproducible.sh [app|phone]` (default `app`) builds the signed bundle of one module twice from the same checkout, each time after `clean`. It checks that both have the expected versionCode and the same set of `base/dex/classes*.dex` files, and that the SHA-256 of their contents is identical. It compares dex and not whole bundles, because it is about the compiled code, not the signature.

`scripts/verify-release.sh [app|phone]` checks the signed bundle. For the names left readable, it counts the renamed classes in the module's `build/outputs/mapping/release/mapping.txt` and fails if there is any. The rule that keeps names is in `app/src/main/keepRules/rules.keep` and `phone/src/main/keepRules/rules.keep`.

Both scripts need the signing key and `tools/bundletool-all-1.18.3.jar` (not in git, from https://github.com/google/bundletool/releases).
