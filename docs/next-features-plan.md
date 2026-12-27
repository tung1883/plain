# Implementation plan: roadmap items 21 to 26

For whoever builds this next, person or agent. Written 2026-12-19 against
`main` at `40d21a8`. Check the code before relying on a detail here: the file
and method names were read at that commit, and the protocols and third-party
libraries named below have not been tried in this project.

## 1. What to build

| Order | Roadmap | Feature | Size |
|---|---|---|---|
| M1 | 21 | Authenticator | Small |
| M2 | 22 | Payment QR, bookkeeping, subscriptions | Medium |
| M3 | 23 | Commands typed from the keyboard | Small |
| M4 | 24 | Notification digest, history, triggers | Medium |
| M5 | 25 | One file viewer, search by meaning | Large |
| M6 | 26 | ~~Heavy AI work on the paired computer~~ (dropped 2026-12-19: the owner does not want it) | n/a |

Not in this plan: plugins (27) and the password manager (28) are a later
milestone. Cloudflare offload was dropped for now. Screen recording was dropped
(the phone has it). Local compiling stays in the separate `termux-rs` app.

A clickable mockup of M1 to M6 in both home styles is at
`design-mockups/final.html`, with still screens in `design-mockups/features.html`.
That folder is gitignored, so it exists only on the owner's PC. The mockups show
intent, not exact layout. Ignore anything in `features.html` about passwords,
Cloudflare or a local shell.

## 2. How the owner wants features

- **General, never built around one app.** A Messenger-only "send to several"
  was built and rejected. It sits in a git stash; do not revive it.
- **Both home styles.** Every screen works in Minimal and in Stage (`Skin`,
  `CloudUi`, `UiKit`, `StageUi`). For a Stage window, add a `PanelKind` and a
  `StageKind`.
- **Find it from search.** Register each feature in `SearchTargets`.
- **No new permission without an opt-in**, and the feature must say why.
- **Vietnamese must render.** Any new font needs all Vietnamese letters; check
  its cmap.
- A direct APK is the distribution. Play Store rules do not constrain the design.

## 3. Build, test, ship

```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.12.101-hotspot"   # JDK 17 fails on pdfium
C:/Android/gradle-dist/gradle-8.7/bin/gradle.bat testDebugUnitTest assembleDebug
C:/Android/sdk/platform-tools/adb.exe install -r app/build/outputs/apk/debug/app-debug.apk
```

- If Gradle cannot connect to its daemon, set
  `GRADLE_OPTS=-Djava.net.preferIPv4Stack=true`.
- The debug key on the owner's PC matches the installed app, so `install -r`
  keeps data. Never uninstall the app: it holds notes, flows and the vault.
- Test phone: Galaxy A22 (`SM-A225F`), Android 13, not rooted.
- Banking apps refuse to run while USB debugging is on.
- `uiautomator dump` briefly switches off accessibility services.
- Test automation with harmless apps (Calculator worked well). Do not test with
  messaging apps unless the owner asks. Back up `files/automations.json` before
  editing flows, and remove only what you added.
- CI (`.github/workflows/ci.yml`) runs unit tests, the debug build and an
  emulator test.
- One feature per branch and pull request, as `CONTRIBUTING.md` says. Commit,
  push and merge only when the owner asks. Add the AI attribution line your tool
  gives you.

## 4. Shared groundwork (do inside M1)

**Secrets at rest.** Add `SecretBox`: AES-256-GCM with a non-exportable key in
Android Keystore, for authenticator secrets, notification history and the
account number. Unit-test the framing; the Keystore part needs a device test.
For encrypted export, derive a key from a passphrase with
`VaultCrypto.deriveKey` and use AES-GCM. See open question 1.

**QR codes.** Use ZXing `core` (Apache-2.0, pure Java) for both reading and
drawing. Prefer it to ML Kit barcode, which is closed source. `ScanPanel` and
`ScanTextActivity` already take a photo for text recognition: reuse their camera
and permission handling. Keep decoding in a pure class with tests.

**Locking.** Add `Lock.CODES` and `Lock.MONEY` so each section has its own PIN
gate, and check that "lock all" covers them.

**Screens with secrets** set `FLAG_SECURE`. Automation already refuses to read
or press anything in Plain's own package (`AutomationService.offLimits`); keep it
that way.

## 5. M1: Authenticator

Scope: add an account by QR (`otpauth://`), by typed base32 secret, or from a
Google Authenticator export QR (`otpauth-migration://`, a base64 protobuf; parse
the few fields by hand). List codes with a countdown, search, tap to copy,
rename, delete. Encrypted export and import.

- Pure classes: `Totp` (RFC 6238; SHA-1, SHA-256, SHA-512; 6 or 8 digits; any
  period), `Base32`, `OtpUri`, `OtpMigration`.
- Store: one JSON file, its secrets sealed with `SecretBox`.
- UI: `AuthActivity` and a Stage panel.
- Copying to the clipboard: mark it sensitive on Android 13 and above.

Done when: RFC 6238 test vectors pass; a code from a test account on a real
site is accepted; export, delete, import restores the accounts; a screenshot of
the list is blocked. Tell the owner to keep their old app until each account has
been verified.

## 6. M2: Money

**Read and draw VietQR.** It is an EMVCo tag-length-value string: bank BIN and
account number inside tag 38, currency 704 in tag 53, amount in tag 54, note in
tag 62, CRC16 (CCITT-FALSE) in tag 63. Verify the layout against the NAPAS
specification before coding it. Pure class `VietQr` with encode, decode and CRC
tests. Ship a bank BIN list as an asset.

- Scanning shows the name (if the QR carries one), bank, account and amount.
  "Open bank" launches the chosen bank app; do not promise to pre-fill it.
  Plain never pays.
- "My account" (bank and number) is typed once and sealed with `SecretBox`.
  Before first use, ask the owner to scan their own QR with their bank app and
  check the account name.

**Bookkeeping.** Entries: amount (integer đồng), category, note, time, source.
Add by hand, from a scan, or in search (`spend 35k coffee`, beside the `todo`
and `note` capture in `QuickActions`). Month view with a total and daily bars.
Parse amounts such as `35k`, `1.2tr` and `45.000` in one tested class that M3
reuses. CSV export.

**Subscriptions.** Name, price, period, renewal day. Monthly total, upcoming
list, a reminder a few days before. Suggestions from notifications arrive in M4.

Done when: a generated QR is read correctly by the owner's bank app; month
totals and renewal dates are unit-tested, including short months.

## 7. M3: Type to do

In `PlainKeyboardService`, when the text before the cursor starts a command
(`;`), show suggestions above the keys. Nothing runs without a tap.

| Command | Result |
|---|---|
| `;otp github` | inserts the current code |
| `;qr 50k lunch` | inserts a VietQR picture |
| `;sub netflix 260k 15` | adds a subscription |
| `;addr` and other saved snippets | inserts the text |
| `;<flow command>` | runs a flow (`AutoCommands`) |

- Parser: a pure class, tested, including Vietnamese Telex input not breaking
  command words.
- Picture insert: `commitContent`, falling back to the clipboard, as
  `sendSticker` already does.
- Never active in password fields.
- `;otp` needs the codes lock open; otherwise offer to unlock.
- Delete the typed command only when the result has been inserted.

Done when: each command works in a plain text field, the picture falls back
cleanly where images are refused, and normal typing is unaffected.

## 8. M4: Notification access

A `NotificationListenerService`, off until the user enables it.

Build in this order, each usable alone:

1. **Quiet and digest.** For flagged apps, cancel the notification and keep it;
   post one digest at chosen times. Allow list by app and sender. Never hold
   calls, alarms or ongoing notifications.
2. **History.** Searchable, sealed with `SecretBox`, with a retention limit and
   a clear button. Off by default for apps the user excludes.
3. **Bookkeeping suggestions.** Parsers for balance notifications go to "To
   confirm"; nothing is recorded without a tap. Parsers are data-driven, one
   pattern per bank, tested on samples the owner provides with numbers changed.
   Do not invent sample formats and call them verified.
4. **Triggers.** A flow runs when a chosen app (and optionally sender) posts.
   Anyone who can message the user can set one off, so: each trigger names one
   app, has a rate limit, and asks before running any flow that types or sends.

Check how this interacts with `ForegroundExtras`, which switches accessibility
off for banking apps: a triggered flow must not run then.

## 9. M5: Viewer and search by meaning

Two pull requests at least.

**Viewer.** One activity that opens images, video, audio, PDF and text from
search and from other apps. Reuse `ZoomImageView`, the vault viewers, the
recorder player and `PdfiumSource`. Do not attempt faithful Word or Excel
rendering.

**Search by meaning.** Start with a **spike** and report numbers to the owner
before building UI:

- image and text embedding model (MobileCLIP class) through ONNX Runtime or
  TensorFlow Lite on the A22: model size, seconds per image, memory, and whether
  results are useful;
- Vietnamese queries by translating to English first with ML Kit, which Plain
  already includes.

Then: models downloaded as packs (extend `PackStore`, which already resumes and
checks SHA-256), indexing as a `JobQueue` job that runs while charging and can be
paused, vectors on disk with brute-force search, results merged into the
existing search. Images first; speech transcription (Whisper class) and video
frames only after images are good. The vault is never indexed.

Done when: indexing survives a restart, search stays responsive while indexing,
and the owner judges the results on their own photos.

## 10. M6: Offload to the computer (DROPPED, not built)

Setting: **My computer** or **Off**. The phone already talks to `plaind`
(repository `tung1883/plaind`, checked out beside this one) through
`DevProtocol`, so this needs a matching change there.

- Protocol messages: ask, partial answer, done, error, cancel; job queue on the
  phone for when the computer is unreachable.
- On the computer, `plaind` calls a local model server (the owner has Ollama
  installed). Do not expose that server to the network.
- Never send vault files, authenticator secrets or notification history.
- Say plainly when the computer is off. Never fail quietly.

## 11. Also worth doing

- APK size: 82 of 152 MB is Stockfish. Build it with `NNUE_EMBEDDING_OFF`,
  download the network as a pack and set `EvalFile`. Turn on `minifyEnabled`
  for a release build. Independent of the milestones.
- There is no release signing key. Create and back one up before publishing an
  APK; changing keys later forces users to uninstall.

## 12. Open questions for the owner

Ask before the milestone that needs the answer. Recommendation given for each.

1. **M1:** seal secrets with a Keystore key plus the section PIN (recommended:
   usable from the keyboard), or with the vault's passphrase (stronger against
   someone with the unlocked phone; the owner was earlier told "the vault's
   encryption", so confirm).
2. **M2:** which banks first? (The phone has TPBank and BIDV.)
3. **M4:** how long to keep notification history? Suggested: 30 days.
4. **M5:** what matters most to find: photos and screenshots, or documents and
   recordings? Suggested: photos.
5. **M6:** which model on the computer?

## 13. Build status (2026-12-19)

All of M1 to M5 are written (M6 was built, then removed at the owner's request), unit-tested and build with `assembleDebug`. **None of it has been run on
the A22 yet** (no device was connected); the unit tests cover the pure parts only. Not done: nothing
was committed, pushed or opened as a pull request (one branch per feature is still to do), and the
APK size and release key items in section 11.

| Milestone | Where | Tests | Needs a device check |
|---|---|---|---|
| M1 Authenticator | `Totp`, `Base32`, `OtpUri`, `OtpMigration`, `SecretBox`, `AuthStore`, `AuthView`, `QrCodec`, `QrScanActivity` | RFC 6238 and 4226 vectors, export/delete/import, QR round trip | camera scan, Keystore, a code accepted by a real site, `FLAG_SECURE` |
| M2 Money | `VietQr`, `MoneyAmount`, `Ledger`, `Subscriptions`, `MoneyAccount`, `MoneyView`, `SubReminder` | CRC check value, QR round trip, month and short-month sums | the generated QR in the owner's bank app (written from the public format, not the NAPAS document: **verify**), bank app launch |
| M3 Keyboard commands | `KeyCommands`, `KeyCommandRunner`, `KeySnippets`, hooks in `KeyboardRoot` | parser, Telex folding | the strip in a real field, picture insert |
| M4 Notifications | `NotifListener`, `NotifRules`, `NotifHistory`, `NotifParsers`, `NotifDigest`, `NotifView` | rules, digest times, history, pattern matching | enabling access in Android settings, holding and the digest. **No bank patterns are built in**: add them from real samples |
| M5 Viewer, meaning | `ViewerActivity`, `SemanticModel`, `SemanticPack`, `SemanticIndexer`, `SemanticSearch`, `ClipTokenizer`, `VectorIndex` | tokenizer matches a reference, vector file survives a cut tail | everything on the phone: model speed, memory, usefulness on the owner's photos |

**M5 spike, run on the PC only.** `Xenova/mobileclip_s0` fp32 (vision 45 MB, text 170 MB): 4 of 4 sample
photos found by 11 of 11 queries, about 29 ms per photo on a desktop CPU. The int8 files in the same repo
give wrong rankings, so the pack is fp32 (about 215 MB). The text model needs the token ids padded with
**0**, not with the end token. The A22 timings, memory and the owner's own photos are not measured.
Apple's licence for MobileCLIP is research-only: the owner should read it before relying on this.

Choices made for the open questions, all easy to change: M1 keystore key plus the codes PIN; M2 the bank
list is a general one; M4 history 30 days (7, 30 or 90 selectable); M5 photos first.
Triggers (M4) only post a notification: the flow runs after a tap and the usual confirmation.

### Device check on the A22 (2026-12-19, Android 12, Plain debug build)

Done by hand over adb, with made-up data. Passed: Authenticator (typed key; code equals an independent TOTP;
stored sealed; survives a reopen; screen hidden from screenshots), Money (month, `35k` parsing, sealed
account, `;spend` and `;qr` from the keyboard; the QR decodes with OpenCV and its CRC checks), `;otp` from the
keyboard (inserts the right code, removes the command), the viewer (text, image, PDF, refuses Plain's own
files), Notifications and Search by meaning screens open.

Bug found and fixed on the device: `SecretBox` passed its own nonce and the Android Keystore refuses that,
so nothing sealed was ever saved (the JVM tests could not show it). Now the cipher makes the nonce.

Not yet checked: camera QR scan, notification access (hold, digest, history, triggers), downloading the
model and indexing photos.

### Device check 2 (2026-12-22): shared models, Memory, speech, screenshots, notifications, photos

Models are now shared packs (`ModelPack`: CLIP 207 MB, e5-small 129 MB, Whisper base.en 74 MB) behind one
"Memory and models" page. Passed on the A22 with made-up data: all three downloads and checksums; Memory read
notes and clipboard and found "internet login for the apartment" (0.83) and "teeth doctor visit" (0.84) with
nothing returned for unrelated phrases; speech: a 10 s TTS clip came back word for word (same as the PC
reference); payment screenshot: a made-up Vietnamese transfer gave 1.250.000d, receiver and note, a "failed"
screenshot was ignored; notification access: history saved sealed, a held app's notifications were marked
held; photo search: "a pizza" and "snowy mountain" ranked the test photo first, "a cat" second, "a car on the
road" missed among 2100 real photos.

Found and fixed: links, addresses and short fragments in the clipboard scored like everything (0.75 to 0.82)
and buried real matches, so they are no longer indexed (`MemoryItem.worthReading`). A transcription job queued
before speech was switched off would still run: now it checks the switch.

Not tested: camera QR scan (needs a person), the digest posting at its time, reading a transcript or hit from
a locked section (the recorder and notes locks hid them, as designed), Vietnamese speech (English only).
Open point: switching on Transcribe processes every recording on the phone (140 here, about 750 MB of
audio): worth a "last N days" choice.
