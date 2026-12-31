# Contributing

Issues and pull requests are welcome, in English or Portuguese. One person maintains this project, so an answer can take a while.

- **Bug:** say if it happened on the phone or the watch, the model, the Android or Wear OS version, and the steps.
- **Large change:** open an issue first, so nobody works in vain.
- **Security or a flaw in the proof:** see [SECURITY.md](SECURITY.md).

By contributing, you agree that your contribution is under the [Apache License 2.0](LICENSE).

## Before a pull request

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## Rules of the project

- No internet permission, ads, analytics or account.
- The hash rule in [docs/GOLDEN_VECTORS.md](docs/GOLDEN_VECTORS.md) does not change: old rolls must stay checkable.
- Every text exists in Portuguese (`values`) and English (`values-en`). A test compares the two.
- Claim only what the math proves.

Labels such as `REL-03`, `UI-SPEC` or `RESEARCH` in comments point to internal notes that are not published. The comment itself says what matters.

Compose derives keys from positions in the source, so even a comment edited in a screen file changes the hash of the build. That is expected; it only matters when comparing a commit with its own release.
