# PackList

Android packing list app. Make reusable packs, tag them with trip types, and each trip builds its own checklist.

- **Packs** are templates. Checking things off on a trip never changes the pack.
  New pack items are added to current and upcoming trips that use it; edits and deletions stay in the pack.
  Deselecting a pack on a trip removes its items, except ones another selected pack also has.
- **Trip types** are your own tags (Beach, Work, Flying). Picking them on a trip suggests matching packs.
- **Items** added to a trip can stay on that trip or be saved to a pack too. Quantities can be per day.
- **Washing machine** choices multiply per-day clothes (One wash ×0.5, for example). Make your own in Settings.
- Everything is stored on the phone. Settings has backup and restore.

## Install and update

GitHub Actions builds every push to `main` and publishes `PackList.apk` to the
[latest release](https://github.com/bt1002/PackList/releases/tag/latest). Install it once from there.
After that the app checks for a newer build each time it opens, and **Settings > Check for updates** does it on demand.

The repo must be public for in-app updates, because the app downloads them without a GitHub login.

`app/debug.keystore` is committed on purpose: every build needs the same signature to update in place.
It's a throwaway key, so don't reuse it for a Play Store release.

## Code

- `data/PackLogic.kt`: all packing rules, plain Kotlin, covered by `PackLogicTest`
- `data/Store.kt`: saves everything as JSON in SharedPreferences
- `update/`: release check, download and install
- `ui/`: Compose screens
