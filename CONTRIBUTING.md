# Helping

Reports are as useful as code: say which SBrick, firmware version (shown in the app) and phone you have. Français bienvenu.

**Add or fix a language.** Copy `app/src/main/res/values/strings.xml` to `values-xx/strings.xml` and translate it (leave out `app_name`). Then add the code to `res/xml/locales_config.xml` and to `LANGS` / `LANG_NAMES` in `BaseActivity.java`. The translations were written with the help of an AI and still need to be read by native speakers: corrections are very welcome.

**Code.** Plain Java, no library. Everything in `core/` is free of Android screens and covered by tests.

```
./gradlew lintDebug testDebugUnitTest
```

The tests open every screen and leave pictures in `app/build/screens`.

- `core/Engine.java`: turns touches into power on each output
- `core/Protocol.java`: bytes sent to the SBrick
- `Link.java`: one Bluetooth connection
- `Hub.java`: search, connections, running board
- `PadView.java`: the board itself
- `tools/make_sounds.py`: makes every built-in sound

**Release.** Push a tag such as `v1.0.1`: GitHub builds the APK and creates the release. It is signed when these repository secrets exist: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`. Raise `versionCode` in `app/build.gradle` first. Never commit the key.
