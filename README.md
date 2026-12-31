**English** · [Português](README.pt-BR.md)

![Deadly Loudmouth Dice](docs/store/images/en-US/feature-graphic.png)

# Deadly Loudmouth Dice

A six-sided die for Android phones and Wear OS watches. It seals a secret before you roll and lets you check it afterwards, inside the app or with any SHA-256 tool.

> Not on Google Play yet. For now, build it from source.

| | Sealed | Rolled | Verified |
|---|---|---|---|
| **Phone** | <img src="docs/store/images/en-US/phone-1-seal.png" width="200" alt="Phone: the seal is shown before the roll"> | <img src="docs/store/images/en-US/phone-2-result.png" width="200" alt="Phone: the result and the verdict"> | <img src="docs/store/images/en-US/phone-3-details.png" width="200" alt="Phone: the values behind the roll"> |
| **Watch** | <img src="docs/store/images/en-US/wear-1-seal.png" width="200" alt="Watch: secret sealed before the roll"> | <img src="docs/store/images/en-US/wear-2-result.png" width="200" alt="Watch: the result"> | <img src="docs/store/images/en-US/wear-3-verify.png" width="200" alt="Watch: the verdict"> |

- Works offline. The app has no internet permission, no ads, no account and no analytics.
- Phone and watch each work alone. When paired, they can show each other's rolls; Google Play services carries the data. See the [privacy policy](PRIVACY.md).
- English and Portuguese, with TalkBack support.

## How it works

1. **Seal.** The app draws a secret, the `serverSeed`, and shows its SHA-256.
2. **Roll.** You tap or shake. The app creates a `clientSeed` from the system's secure random generator mixed with motion, and takes the next roll number, the `nonce`.
3. **Face.** `SHA-256(serverSeed + clientSeed + nonce)`; the first 8 hex characters, mod 6, plus 1.
4. **Reveal.** All three values are shown, and Verify redoes the math.

## Check a roll yourself

Note the seal before rolling. Then, with the values shown after the roll:

```bash
serverSeed=2c5f6d3108c370a0cb06ad155b8f227a010f806d669325756dcf814f69a92194
clientSeed=f41f75dabe55b91765e43da7ebcf2a82af4ab8d2afb344f3d7cd3f08682075bb
nonce=42

printf '%s' "$serverSeed" | sha256sum                        # must be the seal
hash=$(printf '%s' "$serverSeed$clientSeed$nonce" | sha256sum | cut -c1-64)
echo "$hash"                                                 # the result hash
echo $(( 0x${hash:0:8} % 6 + 1 ))                            # the face: 3
```

The exact byte layout, eight test vectors and the size of the modulo bias (under one in a billion) are in [docs/GOLDEN_VECTORS.md](docs/GOLDEN_VECTORS.md).

## What a match proves

It proves that:

- the secret did not change after its seal was shown;
- the face follows from the three revealed values, by a public rule.

It does **not** prove that the draw was fair. The app creates both the `serverSeed` and the `clientSeed`, so a modified copy could redraw until it liked the face, and every check would still pass. Against that, read the source, build it yourself, or [compare the code of a build](docs/REPRODUCIBLE-BUILD.md). Do not use this die to settle a bet with someone whose copy of the app you do not trust.

## Build

You need JDK 21 and the Android SDK, with `ANDROID_HOME` pointing at it. No signing key is needed.

```bash
./gradlew testDebugUnitTest assembleDebug
```

| Module | What it is |
|---|---|
| [`core`](core) | dice math, storage, sync, strings and the unit tests |
| [`app`](app) | the **watch** app (Wear OS 3 or later) |
| [`phone`](phone) | the phone app (Android 11 or later) |

Sync uses `play-services-wearable`, a closed Google library. It only connects two apps with the same package and the same signature, so to test it, sign both with one key.

## Contributing and security

See [CONTRIBUTING.md](CONTRIBUTING.md). For a vulnerability or a flaw in the proof, see [SECURITY.md](SECURITY.md).

## License

Code: [Apache License 2.0](LICENSE). Copyright 2026 Albert E. Souza.

The name "Deadly Loudmouth Dice", the icon and the store images are not covered by that license: all rights reserved. If you publish a modified version, give it another name and icon.

The app also uses AndroidX, Jetpack Compose and Kotlin libraries (Apache 2.0) and `play-services-wearable`, under Google's own terms.
