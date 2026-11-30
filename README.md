# FocusGuard

Personal app and website blocker with usage analytics, for Android (OnePlus / OxygenOS).
Spec and working rules: [CLAUDE.md](CLAUDE.md).

## Build and install
No Android Studio needed. Every push to `main` makes GitHub Actions build the APK and publish it as a Release.

1. On the phone, open the repo's **Releases → latest** page (signed in to GitHub) and tap the `.apk`.
2. Allow your browser to "Install unknown apps" when Android asks (once).
3. Open FocusGuard and follow the setup steps.

Updates install over the previous version as long as the signing key secrets are set (see `.github/workflows/build.yml`).
