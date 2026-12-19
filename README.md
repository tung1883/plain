<h1>
<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Plain logo" width="128">
  <br>Plain
</h1>
  <p align="center">
    A minimal Android phone that still gets work done.
    <br />
    Go back in time and turn your smartphone into a brick.
    <br />
    <a href="#about">About</a>
    ·
    <a href="#download">Download</a>
    ·
    <a href="#documentation">Documentation</a>
    ·
    <a href="CONTRIBUTING.md">Contributing</a>
    ·
    <a href="HACKING.md">Developing</a>
  </p>
</p>

## About

Plain is a home screen for people who open their phone for one thing and look
up an hour later. Apps get no icons, the distracting ones make you wait, and
changing the settings costs a few maths problems. What is left is quick to use:
one search over everything, and a workstation look with a shell, notes and
more when you have real work to do.

## Download

There is no packaged app release yet. Build the APK yourself:
[Developing Plain](HACKING.md).

## Documentation

- The features are described below.
- [plaind](https://github.com/tung1883/plaind) is the companion program for the developer tools.

## Contributing and Developing

Ideas and bug reports are welcome. Read
[Contributing to Plain](CONTRIBUTING.md) before you open a pull request, and
[Developing Plain](HACKING.md) to build it.

## Roadmap and Status

Plain is usable as a daily launcher. The developer tools are the youngest part.

The plan, roughly in order:

|  #  | Step | Status |
| :-: | --- | :----: |
| 1 | Plain home screen | ✅ |
| 2 | Stage workstation look | ✅ |
| 3 | Gating of distracting apps | ✅ |
| 4 | Search across apps, notes and files | ✅ |
| 5 | Predictive typing in the shell | ⚠️ |
| 6 | Correct shell display | ⚠️ |
| 7 | A GitHub screen | ❌ |
| 8 | A Vercel screen | ❌ |
| 9 | Termux | ❌ |
| 10 | Clipboard sync with the computer | ❌ |
| 11 | Scheduled sync | ❌ |
| 12 | Recorder goes to the next recording | ✅ |
| 13 | Recorder playback is easy to stop | ❌ |
| 14 | Chosen plugins work while locked | ❌ |
| 15 | No jobs run while locked | ⚠️ |
| 16 | One PIN prompt | ⚠️ |
| 17 | A dependable job queue | ⚠️ |
| 18 | Offline map areas | ✅ |
| 19 | Maps from OpenAndroMaps data | ❌ |
| 20 | Fewer permissions | ❌ |
| 21 | Authenticator | ❌ |
| 22 | Payment QR, bookkeeping and subscriptions | ❌ |
| 23 | Commands typed from the keyboard | ❌ |
| 24 | Notification digest, history and triggers | ❌ |
| 25 | One file viewer and search by meaning | ❌ |
| 26 | Heavy AI work on the computer | ❌ |
| 27 | Plugins (later milestone) | ❌ |
| 28 | Password manager (later milestone) | ❌ |

### Developer tools

#### Predictive typing in the shell

Echo prediction in the style of mosh is in the code. Try it on slow links.

#### Correct shell display

Fix the printing and formatting errors.

#### A GitHub screen

See and act on repositories from the phone.

#### A Vercel screen

See deployments and their logs from the phone.

#### Termux

Use a Termux environment from Plain.

### Sync

#### Clipboard sync with the computer

Copy on one device, paste on the other.

#### Scheduled sync

Sync at set times without opening the app.

### Recorder

#### Recorder goes to the next recording

Play recordings one after another.

#### Recorder playback is easy to stop

One obvious control that stops it at once.

### Locking

#### Chosen plugins work while locked

Decide for each plugin whether the lock covers it.

#### No jobs run while locked

Known problem: recorder and developer jobs can still run.

#### One PIN prompt

Known problem: some third-party video apps cause repeated prompts.

### Reliability

#### A dependable job queue

Go through the queue logic again.

### Everyday tools

#### Authenticator

One-time codes made on the phone, with an encrypted backup.

#### Payment QR, bookkeeping and subscriptions

Scan or show a payment QR, record what is spent and see what renews next. Plain
never pays by itself.

#### Commands typed from the keyboard

Type `;otp github` or `;qr 50k` in any app and insert the result.

#### Notification digest, history and triggers

Hold back flagged apps until a digest, search past notifications and start a flow
from one. Needs notification access, which is optional.

#### One file viewer and search by meaning

Open images, video, audio and documents in one place, and find them by describing
them. Models are downloaded only when wanted.

#### Heavy AI work on the computer

Small models run on the phone. Larger ones run on a paired computer.

### Later

#### Maps from OpenAndroMaps data

Offline areas exist today. Add OpenAndroMaps as a source.

#### Plugins

A later milestone: scripts that users write to add their own commands, with
permissions granted one by one.

#### Password manager

A later milestone, in a format other password managers can open.

#### Fewer permissions

Ask Android for less, and explain what remains.

## Features

- **Plain home screen**: plain and simple home UI, apps not even getting their own icons
- **Home styles** (Settings, Home style): **Minimal**, the original list, or **Stage**, a workstation look with free windows you drag, resize and maximise (shell, screen mirror, processes, web, notes, to-do, recorder, vault, chess, map, stats and cloud panels), a rail of parked windows, a configurable dock, an app library and search over everything. Stage also themes settings, gates and the keyboard, and has five wallpapers (Eclipse, Contour, Graphite, Dusk ridges, Aurora). If it fails to start twice in a row, home falls back to Minimal
- **Flagged-app gating**: countdown before you can use those gross addictive apps
- **Search**: apps, notes, to-dos, files, contacts and settings in one box. Operators (`"phrase"`, `-word`, `pdf:`, `note:`, `in:week`), a Best match group that learns what you pick, a calculator and unit converter, `todo ...` / `note ...` quick capture, and (opt-in) search inside text, Office, EPUB and PDF files (PDFs with a text layer only)

And when you ever want to change the settings, you need to wait and solve some math problems (we all know you ain't doing no math)

## License

[GPL-3.0](LICENSE)
