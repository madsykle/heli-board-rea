# HeliBoard REA

An offline Android keyboard based on [HeliBoard](https://github.com/HeliBorg/HeliBoard).
REA ships with the iOS 27 Dark theme, rounded keys, Inter lettering and a preview
bubble above each key. You can use multilingual layouts, add dictionaries and
customise the bottom row.

**[Download the latest signed APKs](https://github.com/madsykle/heli-board-rea/releases/latest)** · [Changes](CHANGELOG.md) · [Privacy](PRIVACY.md)

## Choose a keyboard

| Download | What you get | Android package |
| --- | --- | --- |
| **[Release](https://github.com/madsykle/heli-board-rea/releases/latest/download/HeliBoard-REA.apk)** | Everyday keyboard with the dark theme | `com.rea.heliboard` |
| **[Labs](https://github.com/madsykle/heli-board-rea/releases/latest/download/HeliBoard-REA-Labs.apk)** | The same base with optional typing and animation experiments | `com.rea.heliboard.labs` |

Both require Android 5.0 or newer. You can install both together. Each has its
own settings, dictionaries and app storage. To keep your setup, install updates
over the same edition. Switching editions does not migrate your settings.

## Get started

1. Download an APK above and open it on your phone. If Android asks, allow the
   app you downloaded it with to install this APK.
2. Open **HeliBoard (REA)** or **HeliBoard Labs**. Follow the setup prompts to
   enable the keyboard and select it as your input method.
3. Choose your languages. In **Appearance → Colors**, select **iOS 27 Dark**
   and turn on key borders if you are upgrading from another theme.
4. Try the keyboard in a blank note. For a custom bottom row, see the
   [layout guide](layouts.md#functional-key-layouts).

Glide typing requires a compatible native library supplied separately. Only load
libraries you trust. For more languages and emoji search, see the
[dictionary collection](https://codeberg.org/Helium314/aosp-dictionaries).

## Try Labs

Open **Advanced → Labs** in HeliBoard Labs. Start with one change so you can tell
how it affects your typing.

| To try | Choose |
| --- | --- |
| Move the cursor | Enable **Space-bar trackpad**, hold space until the labels disappear, then drag sideways. |
| Keep your original spelling | Enable **Quoted original**. Tap the left suggestion to keep the original or the centre to accept the displayed candidate. |
| Refine the strip | **Equal suggestion slots** changes spacing. **Correction pill** highlights a pending autocorrection. Space keeps its usual behaviour. |
| Check tap accuracy | **Touch offset correction** compares corrected and uncorrected fields. Look at quick deletes per 1,000 taps and the separate row results. |
| Try personal suggestions | Import a [compatible model](MODEL_FORMAT.md) under **Prediction shadow mode**. Shadow mode measures predictions. **Model suggestion order** controls ranking. |

**Compare refinements by field** randomises enabled motion and rendering options
for measurement. Leave it off for consistent behaviour. The strip and model
have separate comparison controls. No personal model is bundled.

## Data and support

The build checks the merged manifest for network permissions and requires
Android backup to be disabled. Clipboard history and learned words can still
be stored locally. Review [privacy and local storage](PRIVACY.md) before use.

[Report an REA issue](https://github.com/madsykle/heli-board-rea/issues/new/choose)
with a synthetic example. Keep messages, clipboard contents and model files private.
See the [contributor guide](CONTRIBUTING.md) and [theme notes](IOS27-THEME.md).

## License and credits

HeliBoard REA is distributed under [GPL v3](LICENSE). The repository includes
the [Apache 2.0 license](LICENSE-Apache-2.0) for AOSP code, the
[CC BY-SA 4.0 license](LICENSE-CC-BY-SA-4.0) for the icon and the
[Open Font License](app/src/main/assets/licenses/Inter-OFL-1.1.txt) for Inter.

- Icon by [Fabian OvrWrt](https://github.com/FabianOvrWrt) with contributions from [The Eclectic Dyslexic](https://github.com/the-eclectic-dyslexic)
- [OpenBoard](https://github.com/openboard-team/openboard)
- [AOSP Keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/)
- [LineageOS](https://review.lineageos.org/admin/repos/LineageOS/android_packages_inputmethods_LatinIME)
- [Simple Keyboard](https://github.com/rkkr/simple-keyboard)
- [Indic Keyboard](https://gitlab.com/indicproject/indic-keyboard)
- [FlorisBoard](https://github.com/florisboard/florisboard/)
- [Upstream contributors](https://github.com/HeliBorg/HeliBoard/graphs/contributors)

Upstream gesture typing work received support from the
[NGI Mobifree Fund](https://nlnet.nl/mobifree) through [NLnet](https://nlnet.nl/project/GestureTyping)
and the European Commission’s [Next Generation Internet](https://ngi.eu) programme.
