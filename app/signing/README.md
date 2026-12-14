# Debug signing key

`lgblack-debug.keystore` signs **debug** APKs (local and GitHub Actions) with one fixed key,
so a new debug APK installs as an update over the previous one instead of requiring an
uninstall (CI runners otherwise generate a new random debug key on every build).

- store/key password: `android`, alias: `androiddebugkey` (the standard Android debug values)
- This key is intentionally public and only for debug builds. Release builds use the
  private key from the `LGBLACK_KEYSTORE_*` secrets (see the main README).
