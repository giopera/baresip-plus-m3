# baresip+ M3: how this fork works

An unofficial, long-lived fork of [baresip+](https://github.com/juha-h/baresip-studio)
(the `video` branch of `juha-h/baresip-studio`) with a custom Material 3 theme. It
rebuilds itself for every upstream release and publishes to a self-hosted F-Droid repo.
The fork's README is [.github/README.md](.github/README.md). Upstream's `README.md` is left
untouched.

| | |
|---|---|
| applicationId | `re.giope.baresipplus.m3` (installs next to the official app) |
| Launcher name | `baresip+ M3` |
| Kotlin package / Gradle namespace | `com.tutpro.baresip.plus` (unchanged on purpose, see below) |
| Theme seed | `#006C4C` |
| F-Droid repo | https://repo.giope.re/repo (GitHub Pages behind Cloudflare; the old github.io URL redirects here) |
| Repo fingerprint (SHA-256) | `13222F3C4E1A049F78EF75A3EB586AD7D40A57F0CDC3E298D2967B69CD34F763` |
| App signing cert (SHA-256) | `015fbbbec9e2063c1e708873cc1e772ff71dd36e75d9a95b0947f58ae02f4770` |
| License | BSD-3-Clause, like upstream |

## Branches

| Branch | Content | Who writes it |
|---|---|---|
| `custom` (default) | A **small patch stack** rebased onto the upstream release tag being built | You (push/merge) and the pipeline (rebase, force-with-lease) |
| `upstream-video` | Mirror of upstream `video` | The pipeline only. Never commit to it |
| `rerere-cache` | Contents of `.git/rr-cache`: every conflict resolution learned so far | The pipeline only |
| `sync/v<version>` | Temporary branch for a rebase-conflict fix PR | AI resolver or you |

Release tags are `custom-v<upstream>-m3.<N>`, e.g. `custom-v85.0.0-m3.0`. Tags are kept
forever, even when old GitHub Releases are pruned. Every release links to its exact
source tag.

## Patch stack

New code lives in new files: the `com.tutpro.baresip.plus.custom` package, `app/custom.gradle`,
`app/src/custom/res/`, `ci/`, `fdroid/` and `.github/`. Upstream files are edited only to
call into it.

**Upstream files touched** (keep this list current when you add patches):

| File | Lines | Why |
|---|---|---|
| `app/build.gradle.kts` | +2 | `apply(from = "custom.gradle")` at the end |
| `app/src/main/kotlin/com/tutpro/baresip/plus/Theme.kt` | +2 −1 | Import of the `custom` package. The `MaterialTheme(...)` call uses `customColorScheme(...)`, `CustomTypography` and `CustomShapes` |
| `app/src/main/kotlin/com/tutpro/baresip/plus/MainScreen.kt` | +15 −8 | A 5-line hook at the top of `DefaultLayout`'s `Scaffold` that draws `custom/PhoneHome` instead. `PhoneVideo` is called instead of `VideoLayout`. Seven declarations go from `private` to `internal` (`checkLockedAndToast`, `spinToAor`, `callClick`, `answer`, `reject`, `transfer`, `showCall`) so the new screens reuse upstream's call logic. `videoClick()` switches the video part of a call back on (see "Adding video"). Each changed line ends in `// baresip+ M3` |
| `app/src/main/kotlin/com/tutpro/baresip/plus/MainActivity.kt` | +9 −7 | The `NavHost` calls our `custom...ScreenRoute` instead of upstream's for the conversation, call history, call details, accounts, codecs, blocked and blocking screens, and `customContactScreenRoute` next to `contactScreenRoute`; one import |
| `app/src/main/kotlin/com/tutpro/baresip/plus/ContactsScreen.kt` | +4 −1 | `ContactsScreen` takes an optional menu and hands it upstream's contact mode, import and export instead of drawing its screen, for the Contacts tab's menu |
| `app/src/main/kotlin/com/tutpro/baresip/plus/ContactScreen.kt` | +7 −7 | `contact/<name>/edit` opens upstream's editor directly and goes back when done, for the contact info screen's edit button; and the swaps of the next row |
| `SettingsScreen.kt`, `AccountScreen.kt`, `AudioScreen.kt`, `AboutScreen.kt` (same folder) | +5 −4 each (About +3 −3) | `Text`, `TopAppBar` and `Switch` are imported from `custom/look` instead of `material3`, `clickable` also from there (not in About), and the back button gets a translated name. See "Restyling a screen". `SettingsScreen.kt` also has one more line, which calls `LanguageSetting()` |
| `app/src/main/kotlin/com/tutpro/baresip/plus/Call.kt` | +1 −1 | `answer()` asks `answerMode()` in `custom/PhoneVideo.kt` for the video mode |
| `app/src/main/kotlin/com/tutpro/baresip/plus/BaresipService.kt` | +1 | First line of `proximitySensing()` hands over to `custom/Proximity.kt` |
| `.gitignore` | +9 | `prebuilt-jni/`, F-Droid build output, keystores, `__pycache__/` |

Fork-only files:

- `app/custom.gradle`: applicationId, derived versioning, `-PprebuiltNative`, release signing.
  It is Groovy because a Kotlin script plugin applied with `apply(from)` can't see AGP's types.
- `app/src/custom/res/values/custom_overrides.xml`: app label, and the launcher background
  `#A8F2CE`, which is primary tone 90 of the seed. The darker seed tone would hide the blue
  "b+" logo. This is a build-type source set (debug and release), so it overrides `main`
  without editing upstream resources.
- `app/src/main/kotlin/com/tutpro/baresip/plus/custom/`: `CustomColors.kt` (generated) and
  `CustomTheme.kt` (typography, shapes, `customColorScheme()`), and the phone-style main
  screen (`Phone*.kt`, see below).
- `app/src/custom/res/values*/custom_phone_strings.xml`: labels of the phone-style screens
  (`m3_*`), in English and the 17 languages upstream translates (bg, cs, de, es, fi, fr, in,
  iw, ja-rJP, nb-rNO, pt, pt-rBR, ro, ru, sv, ta, zh-rCN), plus Italian. The screens reuse upstream
  strings where one exists (Contacts, Accounts, About, ...). When you add a label, add it to every file, or that
  language shows English.
- `app/src/custom/res/values-it/upstream_strings.xml`: Italian for upstream's own texts, as
  upstream has no Italian. It wins over an Italian translation upstream may add; delete the file
  to use upstream's. Texts upstream adds later show in English until they are added here. Texts
  it removes do no harm: `tools:ignore="ExtraTranslation"` keeps them from failing the release
  build. If upstream changes the `%1$s` placeholders of a text, change them here too.
- `app/src/custom/res/values/settings_help.xml`: clearer help texts for the settings, the audio
  settings and the accounts, in English. The Italian ones are in `values-it/upstream_strings.xml`;
  the other languages keep upstream's texts. They say what the code of 85.1.8 does, and they
  win over upstream's, so a change upstream makes to a help text doesn't show. To see such
  changes: `git diff v85.1.8 <new tag> -- app/src/main/res/values/strings.xml`. A text that
  upstream removes does no harm, and one it adds shows as upstream wrote it.
- `app/src/custom/AndroidManifest.xml` and `app/src/custom/res/xml/locales_config.xml`: the
  languages to choose from. `custom.gradle` merges the manifest on top of upstream's, which
  lists the app in Android's language settings (Android 13 or later). The Language row in the
  app's settings (`custom/LanguageSetting.kt`) shows the same list and stores the choice in
  Android, not in baresip's config. When you translate the app into another language, add it to
  `locales_config.xml` too. The build warns that `localeConfig` "was tagged to replace other
  declarations": that is for the day upstream declares its own.
- `upstream.version`: the upstream release `custom` is based on. CI updates it by folding
  the change into the commit that owns the file, so the stack doesn't grow with each release.

### Changing the theme

`CustomColors.kt` is generated with Google's `material-color-utilities` (`SchemeTonalSpot`,
spec 2021, i.e. Material Theme Builder with "Color match" off). To change the seed:

```bash
cd ci/colors && npm ci && node gen-colors.mjs '#RRGGBB'
```

Then update `ic_launcher_background` in `custom_overrides.xml` (use primary tone 90 from
the palette comment in `CustomColors.kt`) and push. When **Dynamic colors** is on in the
app's settings, the wallpaper-based scheme still wins, as it does upstream.

### Phone-style main screen

The main screen is redrawn as a phone app with Material 3 components:

- **Home** (`PhoneHome.kt`): four tabs in a `NavigationBar`, **Keypad**, **Recents**,
  **Contacts** and **Chats**, followed by Voicemail (when the account has a voicemail URI).
  Swipe left or right to change tab (a `HorizontalPager`), except over the lock screen.
  Badges show missed calls, unread messages and new voicemail. Back from any other tab
  slides to Recents and follows the predictive back gesture. A "dial" action (a contact's dial button, `tel:` links from other apps)
  opens the Keypad tab with the number filled in.
  - All but Contacts have a pill-shaped account switcher on top: status dot and account
    name. Tap it for the account list, swipe it for the next or previous account (upstream:
    swipe the main screen), long press to register or unregister, tap the dot
    for the account settings. Its overflow menu has record calls, accounts, settings,
    backup, restore, logcat, about, restart and quit.
  - **Recents** lists the selected account's calls, grouped as in upstream's call history
    (tap: call details, long press: contact, message, block or delete, phone icon: call
    back, pull down: register again). "See all" opens the call history.
  - **Keypad** (`PhoneDialer.kt`, `DialerBody`): a 4×3 keypad (long press 0 for +), a
    keyboard mode for SIP addresses, contact suggestions, and call, video call and
    conference call buttons. Switching account keeps the typed number. Digits also find
    names by the letters on the keys (253733 finds "Alfred"), from the start of any word,
    accents ignored; the matched letters are shown in bold.
  - **Contacts** (`PhoneContacts.kt`) puts a search bar where the account pill is. The list
    is upstream's (favourites first, then by letter, here ignoring case and accents), with a
    call button on each row. Tap a
    contact for its info screen, long press to delete, and use the button to add
    one. The search bar's menu (`PhoneContactsMenu.kt`) has contact mode, call action, import,
    export and delete all. Contact mode, import and export run upstream's own code: its
    `ContactsScreen` takes a menu slot and then draws only its dialogs. Its own screen isn't
    reachable any more. Import is off in "Android" mode, where it would overwrite the app's
    stored contacts.
  - **Chats** (`PhoneChats.kt`) lists the selected account's chats, latest first, unread ones
    in bold, failed messages in red. Tap one to open it, long press to add
    the contact, block or delete; blocked messages and delete all are on top of the account pill's menu
    while this tab shows. The button
    opens a sheet to pick a contact or type a name, number or SIP address. Unlike upstream's
    list, which marks everything read when opened, a chat stays unread until you open it.
    Upstream's own `chats/{aor}` screen is still there, but only opens in a rare case: the
    app is started while a message notification is showing and no message is unread.
- **Call history** (`PhoneHistory.kt`), under upstream's `calls/{aor}` route plus an optional
  `?query=`: calls under day headings with time and duration, filters (all, missed, incoming,
  outgoing, recorded when there are any) and search by name or address. The menu turns the
  history on or off, opens blocked calls and deletes it all (with the blocked calls, as
  upstream).
- **Call details** (`PhoneCallDetails.kt`), route `call_details`: the peer with call, video,
  message and contact buttons, then each call of the row with its result, time and duration, a
  delete button and, when it was recorded, a player and a save button. `recordingFile()`
  repeats how upstream's `Duration()` (`CallDetailsScreen.kt`) merges the two halves of a
  recording: **when upstream changes that, change it here too**.
- **Accounts** (`PhoneAccountsScreen.kt`), route `accounts`: status dot, name and delete
  button. The add button opens a sheet with upstream's own `NewAccount()`, so the checks and
  the defaults of a new account stay upstream's. `deleteAccount()` repeats the steps of
  upstream's delete button.
- **Codecs** (`PhoneCodecs.kt`), route `codecs/{aor}/{media}`: a checkbox for each codec, and
  upstream's draggable list for the order (also as screen reader actions).
- **Blocked** and **Blocking** (`PhoneBlocking.kt`), routes `blocked/{request}/{aor}` and
  `blocking/{aor}`: tap a blocked call for add contact, unblock and delete; the two blocking
  switches show their help text, and rules are added in a dialog.
  Deleting from the blocked calls leaves the blocked messages alone, and the other way round;
  upstream's `Blocked.clear()` and `remove()` delete both.
- **Contact info** (`PhoneContact.kt`), route `contact/{name}/old`, which Navigation prefers to
  upstream's `contact/{uri_or_name}/{kind}`: call, video, message and email buttons, every
  address (tap to call, long press to copy), the last calls with the selected account, a star
  for favourites, edit and delete. Adding and editing stay in upstream's `ContactScreen`.
- **Conversation** (`PhoneChat.kt`), under upstream's `chat/{aor}/{peer}` route. Messages from
  the same side within five minutes form a group with one time below it, days are separated,
  and failed messages are red with the reason. Tap a message for its time, long press to
  copy, select text, delete or (when it failed) send again. Tap the name for the contact; the
  menu has email, add contact, block and delete chat. The account is shown when there are
  several. The view follows new messages unless you have scrolled up. `sendMessage()` repeats
  the send steps of upstream's `NewMessage` (`ChatScreen.kt`), which are inside a button
  handler and can't be called: **when upstream changes those, change them here too**. One
  difference: a missing telephony provider is reported before the message is stored. A message
  shows ✓ only when the other side has answered. Upstream isn't told when there is no answer at
  all (`send_resp_handler` in `baresip.c` drops that case), so `messageState()` in `PhoneChats.kt`
  counts a message as failed after 40 seconds without one.
- **Wide and low windows**: from 600dp wide (tablets, phones in landscape) the tabs move to a
  `NavigationRail` at the side and lists stop at 840dp. In a low window (`isShort()`) the keypad
  and the call screens use two panes, so that the call and hang-up buttons always fit.
- **Account list** (`PhoneAccounts.kt`): every account with its status dot, the selected one
  checked. The dots are upstream's icons, which the service sets: green registered, yellow
  registering, red failed, white not registering (colour-blind set when that option is on).
- **Calls** (`PhoneCall.kt`): full-screen incoming (decline, answer, video; who diverted the
  call), outgoing and in-call screens. In a call: mute, keypad (DTMF), audio output,
  hold/resume, video, add call, transfer (blind or attended, with contact suggestions),
  message and contact, plus call info, the ZRTP lock and a "Recording" note. Recording itself
  can't be switched during a call: upstream loads that module before the call starts.
  When space is short (large text, landscape, a call on hold) the avatar shrinks so that the
  timer stays in view. Whether the other side has put you on hold is looked up twice a second
  (`heldByPeer()`), because upstream's `Call.held` is a plain variable that Compose can't watch.
  - **Add call** puts the call on hold and opens the dialer (`PhoneDialer`); closing the
    dialer without calling resumes it. Calls on hold show as cards to switch to.
  - **Audio output** (`AudioOutput.kt`): with two outputs (phone and speaker, or headset and
    speaker) the button switches between them; with more (Bluetooth) it opens a list. It uses
    the same three ways to route the sound as upstream's `ensureCommunicationMode()` and
    keeps upstream's `speakerPhone` flag right.
  - **Conference calls** show everyone in a list, each with a hang-up button, with mute, audio
    output, add person and end call below. Ending it hangs up one call every 700 ms, because
    upstream's `ConnectionService` drops a hang-up that follows another within 500 ms.
- **Video calls** (`PhoneVideo.kt`): upstream's `VideoView` full screen with mute, audio output,
  switch camera, stop video and hang up, and snapshot, security and call info on top. Tap the
  picture to hide or show the buttons. The call info asks for video statistics only while
  there is video: upstream's `call_stats()` returns uninitialised memory otherwise and crashes
  the app. In landscape the buttons are at the left, because baresip draws your own picture at
  the bottom right of the video.
  - **Adding video** to a call answered without it: upstream answers such calls with
    `VIDMODE_OFF`, which makes baresip drop the video part for the rest of the call. So
    `answerMode()` keeps that part but switches it off: the other side sees it as inactive and
    the camera stays closed until you tap Video or accept the other side's request.

**Proximity sensing** (`Proximity.kt`) turns the screen off at the ear during calls, as
upstream's does, but pauses on speakerphone and during video. It looks at the speaker and video
state once a second during a call, so the patch needs a single line in `BaresipService.kt`
instead of a hook wherever those change. It does so on its own thread, because the question
about video waits for baresip, which can be busy drawing. Remove that line to get upstream's behaviour back.

Upstream's `MainScreen` still runs around it: lifecycle, permissions, the service-event
dialogs are unchanged. The new screens call upstream's
functions (`callClick`, `answer`, `showCall`, ...) and read its `ViewModel`, so call
handling stays upstream's. The cost: changes to how upstream *draws* the main screen don't
show up here, and if upstream renames one of those functions the build fails. The
pipeline then opens the `automation-failure` issue. Fix it in `custom/Phone*.kt`, or set
`PHONE_UI = false` in `PhoneCommon.kt` to fall back to upstream's layout.

### Replacing other screens

Done for the conversation, call history, call details, contact info, accounts, codecs, blocked and
blocking screens. The big forms (settings, account, audio, contact editor) and About are upstream's,
restyled as described below. A replaced screen no longer picks up what upstream changes in its
own version, so this is for small screens that upstream rarely touches.

Every upstream screen registers itself through an extension like
`fun NavGraphBuilder.aboutScreenRoute(navController)` (e.g. `AboutScreen.kt`). They are all
called from the single `NavHost { ... }` block in `MainActivity.kt` (`NavHost(navController,
startDestination = "main")`). To replace a screen without touching its upstream file:

1. Write the new screen in the `custom` package, e.g. `custom/AboutScreenM3.kt`, with its own
   `fun NavGraphBuilder.customAboutScreenRoute(navController: NavController)` that registers
   **the same route string** (`"about"`) and the **same arguments** as upstream's.
2. In `MainActivity.kt`, swap that one call: `aboutScreenRoute(navController)` becomes
   `customAboutScreenRoute(navController)`, plus one `import com.tutpro.baresip.plus.custom.*`
   line if it is not there yet. That's one changed line per screen; add it to the table above.
3. Reuse upstream's view models and `Api`/`BaresipService` state as they are. Don't copy
   them, so upstream fixes keep flowing in.

The main screen is the exception: it has no separate route file, so it is hooked inside
`DefaultLayout` instead (see above).

### Restyling a screen

For the big forms, where a copy would miss upstream's changes, `custom/look/Look.kt` has
`Text`, `TopAppBar` and `Switch` with the signatures of `material3`'s. A screen that imports
them from there keeps all of its code, and new settings appear by themselves. They map what
upstream hard-codes to the theme: 18 sp labels to `bodyLarge` with a 48dp touch target, bold
18 sp labels (rows that open another screen) to a row with an arrow, tinted bars to a plain
one. `Switch` takes its name for screen readers from the text composed just before it,
and a ringtone's name after its label gets at most half of the row.
Its `clickable` puts a help button beside the text fields that have a help text. Upstream opens
the text with a tap on the field, but the field takes the tap for its cursor.
Upstream's dialogs are painted in `surfaceVariant`, which `customColorScheme()` sets to the
colour Material 3 dialogs have.

Swap only these three imports, and add others in the same block, as `clickable` is: Kotlin
prefers it over foundation's, whose import stays, because it needs no default arguments. Changing
the import of `OutlinedTextField` conflicted in 17 of the 32 releases from v83.0.1 to v85.1.8.
`Icon` sits next to import lines that upstream has changed, and
swapping it conflicted in 24 of the 32 releases from v83.0.1 to v85.1.8. With the current
patches, all 32 apply without a conflict.

## Never change the package or namespace

`libbaresip.so` exports JNI functions named `Java_com_tutpro_baresip_plus_<Class>_<method>`,
and the C code calls back into `com/tutpro/baresip/plus/...` by name. The prebuilt native
library therefore only works while class and method names stay identical. Only the
`applicationId` differs. Upstream's ProGuard rules (`-dontobfuscate`) keep the names
intact through R8.

## Native libraries (prebuilt-JNI mode)

The native build (NDK + FFmpeg + codecs, from `libbaresip-android`) is slow and fragile,
so release builds take the `.so` files unchanged from the **official upstream release APK
of the same version**:

1. `ci/fetch-prebuilt-jni.sh <version>` downloads that release's `app-release.apk`,
   verifies upstream's signing certificate (`ci/upstream-cert.sha256`), and extracts
   `lib/<abi>/*.so` into `prebuilt-jni/`. Libraries that AndroidX AARs provide are left
   out, because Gradle packages those itself.
2. `gradle -PprebuiltNative=true assembleRelease` disables CMake, adds `prebuilt-jni/` as
   a `jniLibs` dir, and ships the files byte-for-byte (no stripping, so no NDK is needed).
   The build refuses to start if `prebuilt-jni/VERSION` doesn't match the sources.
3. `ci/check-jni.py --apk <apk>` checks that every Kotlin `external fun` has an exported
   symbol (or is registered with `RegisterNatives`). It also checks that every Java method
   the C code calls back (`GetMethodID`) is still in the dex. CI runs it on every build.

Verified for 85.0.0: 112 `external fun`s, of which 110 are exported symbols and 2 are
`RegisterNatives` (Camera2). All 8 callbacks are present. All 20 `lib/` entries are
byte-identical to upstream. Manifest permissions are identical, except the one that is
scoped to the applicationId.

## Versions are derived, never edited

- `versionCode = upstreamVersionCode * 100 + customRevision`, for example 350 → 35000.
- `versionName = <upstream>-m3.<customRevision>`, for example `85.0.0-m3.0`.
- `customRevision` (0–99) is computed by `ci/derive-version.sh`. It is the next N after the
  existing `custom-v<upstream>-m3.N` tags, or the tag already on HEAD when a run is
  repeated. CI passes it as `-PcustomRevision=N`. Local builds default to 0.
- A new upstream release always starts at `-m3.0`. Its versionCode is higher than any
  `-m3.N` of the previous upstream version, so updates are monotonic either way.

## The pipeline

`.github/workflows/pipeline.yml` is the only entry point. It runs hourly, on any push to
`custom`, on manual dispatch, and when a `sync/*` PR is merged. It chains reusable
workflows with `workflow_call`, because events created with `GITHUB_TOKEN` (tags, releases)
would not start other workflows:

```
sync-upstream ─► plan ─► build-release ─► fdroid-repo ─► notify
   (rebase)     (what     (sign, verify,    (Pages)      (issue open/close)
                 to do)    GitHub Release)
```

- **sync-upstream**: lists upstream Releases and picks the newest one named `baresip+ X.Y.Z`
  that already has `app-release.apk`. Tag typos such as `v85,0.0` are normalised. Tags
  without a Release are skipped until the Release appears, and plain-baresip releases are
  ignored. If that release is newer than `upstream.version`, the workflow:
  1. mirrors `upstream-video`,
  2. rebases `custom` onto the release **tag**, replaying known resolutions from the rerere
     cache,
  3. folds the new version into `upstream.version`,
  4. pushes `custom` (`--force-with-lease`) and `custom-v<version>-m3.0` atomically.
- **plan** (`ci/plan.sh`) decides whether a build is needed. It builds when HEAD is
  untagged and `app/`, the Gradle files or `upstream.version` changed since the last
  release tag, when HEAD's tag has no Release yet, or on `force_release`. It also redeploys
  the F-Droid repo whenever Pages doesn't serve the newest release. That makes every run
  self-healing: a push that lost its own run is picked up by the next hourly run.
- **build-release**: fetches the native libs, builds and signs. CI resolves Maven Central
  through Google's mirror (`ci/maven-mirror.init.gradle`), because
  `repo.maven.apache.org` answers HTTP 429 to shared runner IPs. It then verifies the signer
  against `APP_CERT_SHA256`, the applicationId, the versionName, the lib list and JNI. It
  publishes `<app-id>-<versionName>.apk`, a `.sha256` file and the F-Droid changelog, with
  notes that link the source tag and the upstream changelog. It keeps only the newest 10
  GitHub Releases (their tags stay).
- **fdroid-repo**: downloads the newest 3 releases and runs `fdroid update`, which must be
  warning-free, and `fdroid lint`. It then deploys to GitHub Pages with a landing page and
  QR code, trying a second time after 60 seconds if Pages rejects the deployment. Its URL
  comes from `repo_url` in `fdroid/config.yml`, the single source for the domain. If the Cloudflare variables are set, `ci/cf-purge.sh` then purges the index
  files from Cloudflare's cache and checks that Cloudflare serves the deployed files (see
  below). Upstream's `fastlane/.../changelogs/<code>.txt` becomes each version's
  "What's new". CI generates the `Builds:`/`CurrentVersion*` entries in a scratch copy of
  the metadata, so the committed metadata never changes.
- **notify**: any failed run opens a single `automation-failure` issue, or silently updates
  its body if one is already open. The next green pipeline run closes it.

Other workflows:

| Workflow | Job |
|---|---|
| `ci.yml` | Pull requests into `custom`: actionlint, unsigned prebuilt-mode build, JNI check, APK artifact |
| `dependabot-automerge.yml` | Merges Dependabot patch/minor Actions updates after `ci` passed; leaves majors open |
| `keepalive.yml` | Monthly; re-enables all workflows through the API so the 60-day inactivity rule never disables the schedule |
| `.github/dependabot.yml` | GitHub Actions only (Gradle dependencies come from upstream) |

### Why a GitHub App token is needed

Chaining uses `workflow_call`, so no token is needed for that. However, GitHub refuses
**any** push by `GITHUB_TOKEN` that creates or changes `.github/workflows/*`. Rebasing
`custom` rewrites the commit that adds the workflows, so the sync push, the AI fix branch
and merging Dependabot's workflow updates all need a token with the `workflows`
permission. A GitHub App is used (`SYNC_APP_CLIENT_ID` variable plus `SYNC_APP_PRIVATE_KEY`
secret) because, unlike a PAT, it never expires. Until it is set up, everything works
except pushing a rebase. That first fails when upstream publishes a new release, and the
failure issue tells you.

## Domain: repo.giope.re

GitHub Pages serves the site with the custom domain `repo.giope.re` (repository
Settings → Pages). DNS is proxied by Cloudflare, so:

- GitHub cannot issue its own certificate for the domain, and "Enforce HTTPS" stays off.
  Cloudflare terminates HTTPS and redirects plain HTTP. Keep Cloudflare's SSL mode at
  **Full**: **Full (strict)** needs an origin certificate for `repo.giope.re` that GitHub
  will not issue behind the proxy.
- Cloudflare caches `*.jar` by default. APKs have versioned names, so caching them is
  harmless. But `entry.jar` pins the SHA-256 of `index-v2.json`, so a stale `entry.jar`
  next to a fresh `index-v2.json` makes F-Droid clients fail with a **signing exception**
  until the cache expires. When `CLOUDFLARE_ZONE_ID` (variable) and `CLOUDFLARE_API_TOKEN`
  (secret) are set, `fdroid-repo.yml` runs `ci/cf-purge.sh` after each deploy. It purges
  the index files, then downloads them through Cloudflare and compares them with the
  deployed ones, purging again (up to 10 times) while GitHub's own CDN still serves the
  previous deploy. The job fails if Cloudflare stays stale, which opens the
  `automation-failure` issue.
- The token: Cloudflare dashboard → My Profile → API Tokens → *Create Token* → *Custom
  token*, permission **Zone → Cache Purge → Purge**, zone resources **Include → Specific
  zone → giope.re**. The zone ID is on the zone's Overview page (right column, *API*).
- The alternative to the token is a Cloudflare Cache Rule that bypasses the cache for
  `repo.giope.re/repo/` paths ending in `.jar` or `.json`.
- To change the domain: edit `repo_url` in `fdroid/config.yml` and the custom domain in
  the Pages settings, update `.github/README.md`, and push. The repo signing key, and so
  the fingerprint, stay the same.

## Your own changes

Push or merge to `custom`. A push that touches app code produces the next `-m3.N`
release, and the F-Droid update follows on its own. Pushes that only touch docs or CI
don't release. To rebuild without code changes, run **pipeline** manually with
`force_release`.

## Resolving a rebase-conflict issue

A conflict that the rerere cache doesn't know produces a `rebase-conflict` issue. The
issue lists the conflicting files, the patch being applied and the upstream compare range.
The run fails once. Later hourly runs retry quietly with rerere, but don't re-run the AI
or fail again for the same version.

**With the AI resolver** (only if the `ANTHROPIC_API_KEY` secret exists): it resolves the
conflict on `sync/v<version>` and opens a PR titled `... [sync]`. `ci.yml` builds the PR.
Review the diff of the conflicting files, then **merge it; that is the only click**. On
merge, the pipeline:

1. replays the old stack and takes each resolution from the PR, so rerere learns it,
2. saves the rerere cache,
3. resets `custom` to the PR head (the merge commit itself is discarded),
4. closes the issue and starts a fresh pipeline run, which tags, builds, releases and
   updates F-Droid.

**By hand:**

```bash
git fetch origin && git switch -C fix origin/custom
git remote add upstream https://github.com/juha-h/baresip-studio.git 2>/dev/null || true
ci/sync-upstream.sh rerere-restore
ci/sync-upstream.sh rebase '<new upstream tag from the issue>' --keep-conflict
# edit the files, git add them, git -c core.editor=true rebase --continue; repeat until done
ci/sync-upstream.sh finalize <new version> '<new upstream tag>'
git push origin HEAD:refs/heads/sync/v<new version>
gh pr create --base custom --head sync/v<new version> --title "Rebase custom onto baresip+ <new version> [sync]" --body "Manual conflict resolution"
```

Then merge the PR; everything after that is automatic, as above. A conflict resolved once
is replayed by rerere on every later release.

## Keys

| Key | Where | Secrets |
|---|---|---|
| App signing (RSA 4096, PKCS12, valid until 2056) | `~/keys/baresip-plus-m3/app-release.p12` | `APP_KEYSTORE_B64`, `APP_KEYSTORE_PASSWORD`, `APP_KEY_ALIAS`, `APP_KEY_PASSWORD`; variable `APP_CERT_SHA256` |
| F-Droid repo index (separate key) | `~/keys/baresip-plus-m3/fdroid-repo.p12` | `FDROID_KEYSTORE_B64`, `FDROID_KEYSTORE_PASSWORD`, `FDROID_KEY_PASSWORD` |

Passwords are in `~/keys/baresip-plus-m3/secrets.env` (mode 0600). PKCS12 uses one
password for both the store and the key.

**If you lose the app key**, every installed copy has to be uninstalled (losing its data)
before a build signed with a new key can be installed. **If you lose the repo key**,
everyone has to remove and re-add the repo with a new fingerprint. Back both up offline.

## Phone: updates that install themselves

- **targetSdk check: OK.** Android only lets an installer update an app without a prompt
  (`setRequireUserAction(USER_ACTION_NOT_REQUIRED)`) when the app targets a recent enough
  API level. Android 12 needs targetSdk ≥ 29, 13 needs ≥ 30, 14 needs ≥ 31, 15 needs ≥ 33,
  16 needs ≥ 34 and 17 needs ≥ 35. This app has targetSdk **37** (inherited from
  upstream), which satisfies every Android release up to 17. Upstream tracks the newest
  API level, and future Android versions raise the minimum.
- The installer must also be the **installer of record** (the app that first installed
  it) and must declare `UPDATE_PACKAGES_WITHOUT_USER_ACTION`. F-Droid, Droid-ify and
  Obtainium all declare it. So **install the app from the client you want to own its
  updates**, not with `adb` or a browser download.
- **F-Droid**: Settings → *Automatically install updates*. Unattended installs need
  Android 12 or newer.
- **Droid-ify**: Settings → *Auto-update apps* (*Install updates automatically*). Use the
  *Session installer* (Settings → Installation) and *Disable battery optimizations* for
  reliable background syncs.
- **Obtainium** (alternative that tracks GitHub Releases directly): Settings → *Enable
  background updates* and *Enable background silent installs*.

## One-time manual checklist

Done once, never per release. Pages (Actions source), the secrets, `APP_CERT_SHA256`, the
labels, auto-merge and the workflow permissions are already set up.

1. **Back up `~/keys/baresip-plus-m3/` offline** (both `.p12` files and `secrets.env`), for
   example on an encrypted USB stick plus your password manager. Then you may delete
   `secrets.env` from this disk.
2. **Create the sync GitHub App.** Open
   <https://github.com/settings/apps/new?name=baresip-plus-m3-sync-giopera&url=https://github.com/giopera/baresip-plus-m3&public=false&webhook_active=false&contents=write&workflows=write&pull_requests=write&issues=write>,
   which pre-fills private, no webhook, Contents / Workflows / Pull requests / Issues: write.
   Click *Create GitHub App*.
   - Copy its **Client ID** and run `gh variable set SYNC_APP_CLIENT_ID --repo giopera/baresip-plus-m3 --body <client-id>`.
   - *Generate a private key*, then run `gh secret set SYNC_APP_PRIVATE_KEY --repo giopera/baresip-plus-m3 < <downloaded>.pem`,
     and delete the `.pem` afterwards.
   - *Install App* → only `giopera/baresip-plus-m3`.
3. *(Optional)* AI conflict resolver: run `gh secret set ANTHROPIC_API_KEY --repo giopera/baresip-plus-m3`.
4. **Phone**: add the repo (README link or QR), install *baresip+ M3* from that client, and
   enable unattended updates as described above.
5. **Protect the custom domain**: on GitHub, Settings (of your account) → Pages → *Add a
   domain* → `repo.giope.re`, then add the TXT record GitHub shows in Cloudflare DNS. That
   verifies the domain, so no other repository can claim it. Then set up the Cloudflare
   cache purge described under "Domain: repo.giope.re" (without it, clients can get a
   signing exception right after each release): run
   `gh variable set CLOUDFLARE_ZONE_ID --repo giopera/baresip-plus-m3 --body <zone id>` and
   `gh secret set CLOUDFLARE_API_TOKEN --repo giopera/baresip-plus-m3`.
6. **Test once on the device**: register a SIP account and place an **audio and a video
   call**. That's the only way to confirm the prebuilt native libraries work in this build.
