# PackList

Kotlin/Compose Android app. See README.md for what it does and where the code is.

- Put packing rules in `data/PackLogic.kt` (no Android imports) and test them in `PackLogicTest`.
- Give every field in `data/Models.kt` a default value, or older saves stop loading.
- Never change `app/debug.keystore` or `applicationId`: installed copies could no longer update.
- The in-app updater reads `versionCode: N` from the `latest` release notes written by `.github/workflows/build-apk.yml`. Change both together.
- Pushing to `main` ships an update to Brad's phone. A build passing isn't proof it works on the phone.
