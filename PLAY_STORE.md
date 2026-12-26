# Google Play compatibility

## Handled in the code

- Targets API 36, required for new apps and updates since 31 August 2026
  ([Google's page](https://support.google.com/googleplay/android-developer/answer/11926878)).
- No self-updating: `PLAY=1 ./build.sh` removes the internet and install-packages permissions, which
  turns the updater off. Play does not allow apps to update themselves.
- `BUNDLE=1` makes the `.aab` that Play requires.
- The floating clock's foreground service states its special use.

## Still yours to do before publishing

- A Play developer account. New personal accounts must run a closed test with testers for two weeks
  before going public; check the current numbers in Play Console.
- A private upload key. Do not reuse the `debug.keystore` with its default password.
- In Play Console: declare the special-use foreground service, fill in the data safety form (no data
  collected) and link `PRIVACY.md`.
- Store listing: icon, feature graphic, screenshots and description.
- Test on a real phone first.
