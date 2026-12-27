# Weft

> In weaving, the warp runs vertically and the weft is drawn horizontally,
> back and forth across the loom. On Weft, your thumb is the shuttle.

A free and open-source Android keyboard built with Jetpack Compose and
**Material 3 Expressive**. It takes everything it can from the system:

- **Colors** — the user's Material You palette, dark/light mode and contrast setting.
- **Font** — the device font at the user's chosen size.
- **Emoji** — the system emoji font (no bundled font, no EmojiCompat).
- **Voice** — whichever speech engine is selected in system settings.

Requires **Android 16 (API 36) or newer**.


## Screenshots

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Suggestions while typing"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="An emoji suggestion for pizza"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Emoji picker with search">

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="Long-press for accented letters"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="200" alt="Symbols"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="200" alt="Next-word predictions in dark theme">

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="200" alt="Typing settings">

Taken on an emulator by the Screenshots workflow (`.github/workflows/screenshots.yml`).

## Status

Released and working:

- IME service hosting Compose (lifecycle, saved-state and view-model owners wired up)
- QWERTY, symbols and extra-symbols pages with shift / caps lock and auto-capitalization
- Phone-style number pad, from the symbols page or on its own in number and phone fields
- **Long-press alternates:** accented letters, top-row digits, punctuation,
  currency, and superscripts, subscripts and fractions on the digits. Popups
  wrap into rows instead of running off screen
- Slide along the space bar to move the cursor
- Enter key that adapts to the field (search, send, go, next, done, newline)
- Grapheme-aware backspace with hold-to-repeat (deletes 👨‍👩‍👧 or 🇨🇦 in one press)
- Expressive press motion: keys squish and round out on a spring
- Haptics on every key press, at the strength you choose
- Voice input through the system speech engine, with live partial results.
  Punctuation goes in only when you say it ("period", "comma", "question mark",
  "exclamation point", "colon", "semicolon", "new line"), and the first word is
  capitalized only at the start of a sentence (names, "I" and days keep theirs)
- **Emoji picker** with every Unicode emoji, drawn in the phone's own emoji font:
  category tabs, recently used, skin tones on long-press (remembered per
  emoji), and search by name, keyword or shortcode ("joy", "lol", ":thumbsup:",
  "us" for 🇺🇸). Emoji the font can't draw are hidden
- Setup screen: enable keyboard, switch to it, grant the mic, test field
- Settings to turn suggestions, autocorrect, swipe typing and word learning on or off, and to clear learned words
- **Keys and voice settings:** vibration strength (off, light, normal, strong),
  key sounds (off, quiet, normal, loud; silent when the phone is on silent),
  key height (mini, compact, normal, tall), an optional number row, and "prefer
  offline voice", which asks your chosen speech engine to stay on the phone
- Tools key beside the suggestions: slides out Select all, Cut, Copy, Paste, Clear clipboard and Settings
- In landscape on a phone, the keys shrink so the keyboard takes about half the screen
- **Suggestions:** typo correction that knows which keys are next to each other,
  word completions, and next-word predictions that look two words back ("see
  you" → "later"), in a three-slot strip. Splits run-together words ("letgo" →
  "let go") and fixes contractions ("im" → "I'm")
- **English (US, UK, Canada, Australia):** pick the keyboard language in system
  settings; each has its own spellings ("colour", "organise", "centre")
- Names, places and brands with their capitals ("Seattle", "Priya", "Spotify")
- **Emoji suggestions:** "pizza" offers 🍕, "lol" offers 😂; tap to add it after the word
- **Autocorrect** on space or punctuation; delete right after undoes it, and that
  word is never corrected again
- **Learns from your typing**, stored only on the device: new words (plus the
  system personal dictionary), the words you use most, and which words you
  type together, used by suggestions, next-word predictions and swipe.
  Long-press a suggestion to remove it. Never learns in password, incognito,
  email or web address fields. Settings › View and edit lists everything learned
  (new words, word pairs, words kept as typed, removed suggestions) to edit,
  add to or delete; or clear it all
- Smart spacing: picking a suggestion adds a space; typing `.` or `,` next
  moves it after the punctuation
- **Swipe typing** with Weft's own open source decoder: a tapering trail
  follows your finger, letters light up as you cross them, the best guess
  floats above your finger and previews in the strip, and the word goes in with
  its space so next-word predictions show right away. Delete once to see the
  other guesses, twice to remove the swiped word whole. It learns your swipes on the
  phone: where your thumb tends to land, and which look-alike you mean ("four"
  over "for"). See [docs/swipe-typing.md](docs/swipe-typing.md)

## Download

Signed releases are on the [Releases](https://github.com/jawsh207/Weft/releases)
page. Each one installs as an update over the last.

Every push to `main` also builds a test APK: open the latest successful
[Build run](https://github.com/jawsh207/Weft/actions/workflows/build.yml) and
download the **Weft-…** artifact (you need to be signed in to GitHub). Test
builds are signed with the release key too, so they update in place.

## Releasing

Add `release-notes/vX.Y.Z.md` (a short summary: New / Improved / Fixed) and
push it to `main`. The Build run for that commit runs the tests, builds the
signed, R8-optimized APK, tags the commit `vX.Y.Z` and publishes the GitHub
Release. The release page shows the summary, then a changelog of every commit
since the previous release, then a link to the full comparison. The tag is
the version name; the version code is the Actions run number.

Editing the notes file of a version that's already released updates its
release page (summary and changelog) without rebuilding it.

### Signing

CI needs four repository secrets (*Settings → Secrets and variables → Actions*).
Without them builds still compile and upload a debug APK, but releases are
refused.

| Secret | Value |
| --- | --- |
| `WEFT_KEYSTORE_BASE64` | the keystore file, base64-encoded on one line |
| `WEFT_KEYSTORE_PASSWORD` | keystore password |
| `WEFT_KEY_ALIAS` | `weft` |
| `WEFT_KEY_PASSWORD` | key password (same as the keystore password for PKCS12) |

Keep the keystore and its password backed up privately: Android only accepts
updates signed with the same key, and anyone holding it can sign APKs that
install over Weft. To make one:

```sh
keytool -genkeypair -keystore weft.jks -storetype PKCS12 -alias weft \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Weft"
base64 -w0 weft.jks   # on macOS: base64 -i weft.jks
```

## Building

1. Open the folder in Android Studio (a release that supports AGP 9.1).
2. Let Gradle sync. Android Studio may offer newer dependency versions —
   accepting them is fine.
3. The dictionary is built by the Dictionary workflow and committed to
   `app/src/main/assets/dictionaries/`. To rebuild it locally:
   `python3 tools/dictgen/make_dict.py en_US` (see
   [tools/dictgen/README.md](tools/dictgen/README.md)). The next-word model
   is trained by the Next-word model workflow and committed to
   `app/src/main/assets/models/` (see [tools/nextword/README.md](tools/nextword/README.md)).
4. Run the `app` configuration on an Android 16+ device or emulator.
5. Follow the setup screen to enable the keyboard.

From the command line: `./gradlew assembleDebug`.
Unit tests (prediction engine and typing behavior): `./gradlew test`. With the
real dictionary present, `TypingBenchmarkTest` and `SwipeAccuracyTest` also
score autocorrect, predictions and swipe; see
[tools/dictgen/README.md](tools/dictgen/README.md#benchmark).

## Project layout

A plain-language tour of what each part does is in
[docs/HOW-IT-WORKS.md](docs/HOW-IT-WORKS.md), and every source file opens
with its own description. [CONTRIBUTING.md](CONTRIBUTING.md) has the rules
that keep it that way.

```
app/src/main/java/app/weft/keyboard/
├── ime/        WeftKeyboardService (the IME), TypingController, KeyboardState, KeyboardLog
├── predict/    Dictionary, fuzzy search, ranking, next-word model, learned words, swipe decoder (no Android deps)
├── layout/     Key model, page layouts and key geometry
├── ui/         Compose keyboard, key button with Expressive motion
├── theme/      SystemTheme: dynamic color + MaterialExpressiveTheme
├── voice/      SystemVoiceInput: wraps android.speech.SpeechRecognizer
├── emoji/      Emoji list parser, search, recents and skin tones
└── settings/   SettingsActivity: onboarding, settings pages, learned words
```

## Roadmap

1. ~~Prediction~~ — done, including learning from your own typing (word pairs,
   personal frequency, long-press to remove a suggestion).
2. ~~Full emoji picker~~ — done, with CLDR keyword search.
3. ~~Long-press alternates~~ — done: accented letters, symbols, superscripts and fractions.
4. ~~Settings~~ — done: vibration strength, key height, number row, prefer offline voice.
5. **Large screens** — floating, one-handed and split layouts for tablets and foldables.
6. ~~Gesture typing~~ — done: learns from your swipes and reads their
   timing. Parked ideas (ML decoder, per-person tuning) are in
   [docs/swipe-typing.md](docs/swipe-typing.md#future-improvements).
7. **More languages** — English variants (US, UK, Canada, Australia) done; other
   languages need layouts and dictionaries per subtype.

## FOSS rules for this repo

- Only OSI-licensed dependencies. AndroidX and Kotlin (Apache 2.0) are fine.
- No Google Play Services, Firebase, analytics or proprietary libraries.
- No bundled closed speech or gesture engines.
- Emoji are never bundled: they're drawn with the phone's font. The list and
  keywords come from Unicode emoji data and CLDR (Unicode-3.0), emojilib and
  GitHub gemoji (MIT), built by [tools/emojigen](tools/emojigen/build_emoji.py)
  with each source's license shipped as `assets/emoji/LICENSE-*.txt`, plus
  Weft's own [extra_keywords.tsv](tools/emojigen/extra_keywords.tsv).
- Dictionary and model training data must come from openly licensed sources with no share-alike
  or copyleft terms (see [tools/dictgen/README.md](tools/dictgen/README.md)),
  and every source is credited in the app and in [NOTICE](NOTICE).
- Stays F-Droid compatible (dependency metadata blob is already disabled).

## Zapstore

Weft is set up for [Zapstore](https://zapstore.dev), the Nostr app store. `zapstore.yaml` is
the listing: where releases come from (each GitHub release's signed `Weft-vX.Y.Z.apk` and its notes)
and the text the store shows. The listing's icon is
`fastlane/metadata/android/en-US/images/icon.png`, the launcher icon in a fixed blue, because the
real one takes its colours from the phone's wallpaper. If the launcher icon changes, change this
picture too.

Releases reach Zapstore through **Actions › Zapstore publish**, run from a phone after each
release. It needs a signer app that holds your Nostr key, such as Amber or nsec.app:

1. In the signer, make a bunker connection and copy its `bunker://` link.
2. Here, under **Settings › Secrets and variables › Actions**, add it as a secret named
   `SIGN_WITH`. The same link works for every app and every run.
3. Open **Actions › Zapstore publish › Run workflow**, give your `npub` and run it. Keep the
   signer open: it asks you to approve the connection, within three minutes, then each
   signature.

The first run also claims the app for your key, signing Zapstore's claim with the release key
from this repository's secrets; the key never leaves the run. A claim lasts about two years.
The run builds Zapstore's own publishing tool, zsp, with one added file
(`.github/zapstore/ci_proof_signer.go`) that does that signing. A small patch beside it
(`zsp-signer.patch`) keeps a relay that is down from blocking the request to your signer. The listing shows on zapstore.dev a few minutes
after a run. **Dry run** checks everything (listing, APK, claim) without a signer and sends
nothing.

**Zapstore claim** does the claim alone, for the **Claim this app** button on zapstore.dev:
paste the message it asks you to sign into **Actions › Zapstore claim › Run workflow**, then
copy the `signature:` and `cert:` lines from the run's summary back into the claim dialog.

## License

Weft's code is licensed under the Apache License, Version 2.0, from v1.0.0
on: see [LICENSE](LICENSE). It is distributed on an "AS IS" basis, WITHOUT
WARRANTIES OR CONDITIONS OF ANY KIND. Releases up to v0.11.0 were published
under GPL-3.0-only and stay available under that license.

The bundled dictionaries, next-word model and emoji list are built from third-party data that
keeps its own licenses (Apache 2.0, CC0, MIT-style, Unicode, and CC BY, which
requires credit). None of it is share-alike. [NOTICE](NOTICE) lists every
source; the app credits them in Settings › About.

Copyright (C) 2026 jawsh207

The app carries these texts too, in `app/src/main/assets/licenses/`. When `LICENSE` or `NOTICE`
changes, copy it there as `LICENSE.txt` or `NOTICE.txt`.
