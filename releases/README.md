# Dev APKs (`releases/`)

Teammates on **`main`** install the latest file matching **`AutoPK-dev-*.apk`** (for example `AutoPK-dev-1.1.0.apk`). The **version** in the filename matches Android **`versionName`** in `app/build.gradle.kts`.

## Build (maintainer, from repo root)

```bash
./gradlew packageDevApk
```

This runs **`assembleDebug`** and copies the APK to **`releases/AutoPK-dev-<versionName>.apk`**.

## Git

- On **development branches**, `releases/*.apk` is **gitignored** so APKs are not committed by mistake.
- When updating **`main`**, stage the APK with **`git add -f releases/AutoPK-dev-<version>.apk`**.

See the root [README.md](../README.md) section **Dev APK and `main` branch** for the full workflow.
