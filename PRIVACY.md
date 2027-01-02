# Privacy in HeliBoard REA

Release and Labs run without Android’s internet permission. The keyboard
processes input locally. The app receiving your text, Android itself, enabled
accessibility services and any document provider you choose have their own
data handling policies.

## What stays on the device

| Data | Default behaviour and controls |
| --- | --- |
| Clipboard | History, file retention and clipboard suggestions are enabled by default. The default history retention setting is ten minutes. Review clipboard settings and pinned items if you copy passwords or verification codes. |
| Dictionaries | Personalised dictionaries are enabled by default. Learning can retain words locally. Adding words to the personal dictionary automatically is off by default. |
| Labs counters | Measurements use aggregate counts and timings. Comparisons can persist across sessions and model changes. Reset controls clear the counters they name. |
| Learn from typing | Off by default in Labs. When enabled, a private no-backup file stores up to 2,048 distinct words and 4,096 adjacent pairs with counts. Even a single occurrence can be stored. Clear these separately in Labs. |
| Personal model | A model is optional. Labs imports a copy into private no-backup storage. The file itself contains vocabulary and sequence counts. Exporting it creates a separate copy at your chosen destination. |
| Crash reports | A crash can produce a local report. Inspect it for sensitive details before sharing it. |

Release and Labs have separate app storage. Deleting an imported model does
not delete its original or exported files. A cloud-backed document provider
can sync files you explicitly save there. See the [model guide](MODEL_FORMAT.md).

## What the build checks

The [privacy guard](app/build.gradle.kts) inspects the merged Android manifest,
including permissions contributed by libraries. It rejects the following permissions.

- Network access and state — `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
  `CHANGE_NETWORK_STATE`, `CHANGE_WIFI_STATE`
- Personal data — `READ_CONTACTS`, `READ_CALL_LOG`
- Location — `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`

The guard requires `android:allowBackup="false"`. The
[workflow](.github/workflows/build-apk.yml) checks debug, Release and Labs.
The [manifest](app/src/main/AndroidManifest.xml) still requests vibration,
boot notification and user dictionary access. Active and background gesture
data gathering are disabled in [the gathering settings](app/src/main/java/helium314/keyboard/latin/utils/GestureDataGatheringSettings.kt).

These checks cover the manifest. They cannot protect against a compromised
device, a malicious input destination or untrusted native code loaded for glide.
For the earlier build audit, see the [4.2-rea.1 notes](https://github.com/madsykle/heli-board-rea/blob/701dd5caaef6a500d552c9437ebdc3391642c828/PRIVACY.md).

## Signing and updates

Release and Labs use the same signing key and different package IDs. Android
checks the signing identity when you update an existing installation. Use the
[signed downloads](https://github.com/madsykle/heli-board-rea/releases/latest)
for your edition. If an update fails, check the package and signer before
uninstalling anything. Uninstalling can erase settings and learned data.

The workflow uses four repository secrets, `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Keep the original keystore
and credentials outside the repository. If the signing key is absent, CI skips
the signed artifacts.
