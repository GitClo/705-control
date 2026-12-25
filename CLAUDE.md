# CLAUDE.md — 705 Control

Android app for remote control of an Icom IC-705 over Wi-Fi (the radio's
built-in RS-BA1 network server). Author and owner: Matej Socháň.
Package `sk.sochan.control705`, app name "705 Control".

## Principles

- Code, comments, commit messages, docs and UI strings in English.
- Code style: simple, readable, human-engineered. No over-engineering, no
  "LLM-looking" code (needless interfaces, factories, wrappers, comments
  that restate the code, defensive noise). Comments explain *why*, briefly.
  Match the style already in the project.
- When radio behaviour is unknown, don't guess: measure it (a step in the
  guided radio test, a probe, a log from the real radio).
- The radio decides, not the app: never refuse a radio action in software
  (e.g. no PTT blocking by band/mode; MARS-modded radios exist). The app
  only shows what the radio really does.

## Project layout

```
app/src/main/java/sk/sochan/control705/
  lan/        RS-BA1 LAN protocol: UdpSession (discovery, seq, retransmit, ping,
              idle), ControlSession (login/token/caps/conninfo/streams),
              CivSession, AudioSession, LanConnection (facade), Packets, Wire,
              Credentials, SentPackets, MissingPackets, RadioInfo, SocketBinder
  civ/        CivFrame, FrameSplitter, Bcd, Hex
  radio/      IC-705 knowledge: Commands (CI-V bodies + constants), Mode, Level
              (enum, 14 xx), Function (enum, 16 xx), Band (edges per IARU
              Region, user picks it in onboarding/settings), FilterWidth,
              MeterScale, GpsPosition (23 00 → locator), Ctcss (tone list),
              MemoryChannel (1A 00 record: read, write, clear)
  rig/        Rig (monitor facade), RigState, CommandQueue, Command, Keys,
              Poller, StateDecoder, ScopeAssembler, Scanner (software scan:
              squelch 15 01 per channel, hold, voice-only skips)
  service/    RadioService (foreground, reconnect), RadioSession (link+rig+audio),
              WavelogLink (Live QSO + QSO logging, own thread), RadioNetwork
              (bound to a Wi-Fi only for the radio's own subnet; names,
              VPN, forwarded ports go unbound via system routing),
              KeepAwake, StatusNotification
  audio/      RxAudio (AudioTrack), TxAudio (AudioRecord → radio)
  ui/         MainActivity (phone: panels as a sheet over the scope;
              layout-w600dp: two columns, swapped in place on fold/turn as
              the activity handles config changes), FrequencyActivity
              (own keypad, FrequencyInput), ConnectionStatus, Tuning, Controls (cards, keys,
              switches with lamps, buttons, sliders; see docs/DESIGN.md), Ui,
              Settings-, Onboarding-, DiagnosticsActivity, BatteryExemption
  ui/panels/  Panel + ModePanel, BandPanel (scan, bands, VFO, repeater),
              MemoryPanel, ReceivePanel, TransmitPanel, ScopePanel, CwPanel,
              LogPanel (the tabs)
  ui/views/   FrequencyView, MeterView, SpectrumView, DialView
  radiotest/  RadioTestActivity + RadioTestSession (guided test, own raw link,
              saves log to Downloads, share intent)
  app/        ControlApp, AppSettings (SharedPreferences), CrashReports
  dsp/        Resampler (FIR low-pass + interpolation)
  vad/        SileroVad (ONNX model in assets), VoiceFeatures (voicing, level
              variation), VoiceDetector (hysteresis, silence gate)
  logbook/    Wavelog: WavelogClient (HTTP version, station_info, radio, qso),
              LiveStatus (what/when to report: settled VFO, changes only,
              retry), Qso (one contact → ADIF record), Json (small parser)
  log/        DiagLog (ring buffer 600 lines + sink + tap)
app/src/test/java/…  JUnit 4 tests (see Tests)
docs/PROTOCOL.md      protocol + CI-V + MEASURED IC-705 behaviour — read it first
docs/DESIGN.md        UI design system: palette, type, the three control kinds
```

`lan`, `civ`, `radio`, `rig`, `dsp`, `vad`, `logbook`, `log` are plain Java (no
Android imports) and must stay that way, so they run in JVM tests.

## Architecture rules

- `lan`: one event-loop thread per connection does all protocol work; each
  socket's receive thread only posts packets to it. No locks in sessions.
  Public `LanConnection` methods are thread-safe (they post to the loop).
- `rig`: `Rig` is a monitor (public methods `synchronized`), a timer thread
  sends commands (one in flight, 300 ms reply timeout) and polls
  (fast 150 ms meters, slow 1 s VFO/PTT, settings 2.5 s in rounds).
  Setters update `RigState` optimistically, then queue the set. The UI reads
  immutable snapshots via `rig.snapshot()`; values the user set within
  800 ms are not overwritten by polling (`CommandQueue.recentlySet`).
- Queue keys (`Keys`) are shared by reads and sets of the same setting.
- Service posts all callbacks to the main thread; UI never touches `lan`.
- Launcher entry is an `activity-alias` named `.MainActivity` targeting
  `.ui.MainActivity` (keeps home screen icons across updates). Don't remove.

## Measured IC-705 behaviour (details in docs/PROTOCOL.md 2.2)

- Radio echoes every CI-V frame we send, on or off → echoes are ignored.
- While on, FM refuses `1A 03` (filter width), `14 07/08` (PBT); `1C 01`
  refused without AH-705 tuner → `tunerAvailable = NO`, TUNE hidden.
- Standby (after `18 00`, slow red LED): network stays up, every command
  gets echo + FA. Power state = heartbeat `25 00`: 2 refusals → OFF; any
  frame with data (not bare OK) → ON. `18 01` wakes it (OK ~2.8 s later,
  answers ~5 s).
- POWER button off: radio closes the connection ~5 s later and goes silent;
  can't be woken remotely; network back ~12–20 s after manual power on.
- PTT: `1C 00` reads 1 even where the radio refuses TX (WFM, out of band).
  Real TX = PTT on AND (Po `15 11` > 0 OR Id `15 16` > 0). Measured real TX
  0.4 W FM: Po 16, Id 38. No power out 1.2 s after PTT → EVENT_TX_REFUSED,
  service releases PTT + mic.
- Vd `15 15`: scale 0 V@0, 5 V@75, 16 V@241. BP-272 battery reads 111–114
  (7.4–7.6 V). < 10.5 V → battery → max 5 W, else 10 W. USB charging looks
  like battery. Charging while on (USB): 6.7–6.8 V, matches the radio.
- Stale session: if the app dies without logout the radio keeps our session
  ~40–60 s (conninfo busy with our client name "705 Control", or no answer
  at all). App waits up to 90 s; logout sends token removal twice and the
  service waits up to 1 s on close.
- Deaf session after that: streams granted, scope flows, but CI-V we send
  gets no echo and no answer. Only logout + login helps. `Rig` raises
  EVENT_NOT_LISTENING if nothing (echo or answer; virtualrig never echoes)
  came in the first 3 s, or later after 40 unanswered commands in a row
  (one session went quiet for minutes; short gaps are Wi-Fi loss). A status
  "granted" with ports 0 (after an old session) is a retry, not a grant.
- RF power `14 0A`: 0–255 = 0–100 % of 10 W even on battery (radio greys
  out 75/100 % but accepts 255; output stays 5 W).
- Latency 20–40 ms per command over home Wi-Fi. Scope over LAN = one frame
  per sweep ("part 1 of 1").
- LAN audio: exact zeros while the squelch is closed; not scaled by AF gain.
  Speech came at ~-48 dBFS, so the voice detector uses no gain control
  (every gain tried on air made Silero worse).
- Audio: 16-bit LE mono PCM, default 48 kHz, demodulated audio only — the
  IC-705 provides NO IQ over LAN.
- Repeater: offset `0C/0D` 3 bytes BCD in 100 Hz LE; tones `1B 00/01`
  3 bytes BCD tenths of a Hz BE; `16 5D` 0 off / 1 TONE / 2 TSQL.
- Memories: `07` alone = VFO mode, `08` alone = memory mode, `08 A0 gg gg`
  group (0100 = call channels), `08 cc cc` channel; `1A 00 gg gg cc cc`
  reads/writes a record (FF = empty / clear). No read for the current
  VFO/memory/call mode: the app shows what it switched to.
- GPS `23 00`: latitude, longitude (BCD degrees + minutes MM.mmmm, 01 =
  N/E), then altitude, course, speed, UTC time; `23 00 FF` with the GPS
  switched off. Read every ~10 s; the locator shows in the top bar and
  the LOG tab. Never put a real (the operator's) position in code, tests
  or docs: use public places.

## Build

- Android Studio / Gradle: `app/build.gradle.kts` (compileSdk/targetSdk 36,
  minSdk 29, versionCode/versionName). Gradle wrapper 9.9.0, AGP 9.5.3
  (AGP 8.x doesn't run on Gradle 9.6+). `./gradlew test`,
  `./gradlew assembleDebug`. SDK: `ANDROID_HOME=/opt/android-sdk`.
- Debug builds also carry x86_64 native code for the emulator (AVD
  `test705`, API 36 x86_64; ONNX Runtime crashes under ARM translation).
  The emulator reaches the radio through the PC's network.
- Debug and release builds are signed with different keys: switching
  between them on the phone needs an uninstall.
- Release signing reads env: `KEYSTORE`, `KEY_ALIAS` (default `matej`),
  `KEY_PASS`. The key lives OUTSIDE the repo; never commit it or print its
  password. All releases must use the same key, or users can't update.
- The version is `versionName` / `versionCode` in `app/build.gradle.kts`;
  code reads it as `BuildConfig.VERSION_NAME`.
- Code is Java 8 style with anonymous classes (no lambdas), as it started
  in a sandbox with only `dx`. With Gradle/d8 lambdas work — ask the
  maintainer before converting.

## Tests

- `civ/CivTest`, `lan/LanTest` (obfuscation vectors, seq tracking, ping),
  `rig/StateDecoderTest` (real frames from IC-705 logs), `rig/ScopeAssemblerTest`,
  `radio/BandTest` (band edges per region),
  `rig/RigTest` against `rig/FakeIc705` (behaves like the measured radio:
  echo, FM refusals, standby FA, PTT=1 with Po/Id 0 when refused, deaf
  session).
- `VirtualRigTest`: full stack against wfweb's `virtualrig`
  (`QT_QPA_PLATFORM=offscreen virtualrig --rigs 2 --civ a4 --control-port 0`,
  user/pass `wfweb`), runs only with env `VIRTUAL_RIG=<host>`. The virtual
  rig has no Po/Id, so it checks `pttOn`, not `transmitting`.
- After changing rig/lan logic: run tests, and if behaviour on the real
  radio is involved, test on the radio (Diagnostics → Copy report, or
  Settings → Guided radio test → Save and share).

## Licensing

- All current code was rewritten from docs/PROTOCOL.md (facts), not
  translated from wfweb. Reading wfweb/wfview/kappanhang/Icom docs for
  protocol FACTS is fine; writing new code from them is
  fine; copying or line-by-line translating their code is not.
- License: PolyForm Noncommercial 1.0.0 (`LICENSE`, with the Required
  Notice line). Third-party licenses: `THIRD_PARTY_NOTICES.md` and the
  full texts in `app/src/main/assets/third_party_notices.txt` (shown in
  Settings › Open source licenses); update both when adding a dependency
  or borrowed asset.
- Avoid "Icom"/"IC-705" in app name or icon (trademark); "for IC-705" in
  descriptions is fine.

## Wavelog

- Live QSO like WaveLogGate: POST `{url}/index.php/api/radio` with JSON
  `key, radio, frequency (Hz), mode, power`. Power whole watts (Wavelog 3.2
  rejects decimals). Sent only after the VFO stayed put 1 s and only on
  change (Wavelog asks not to poll); failures retried after 30 s, logged
  once (tag `705/wavelog`). Modes hamlib style: USB/LSB/PKTUSB/CW/RTTY/FM/DSTAR.
- QSO logging (LOG tab): callsign, reports (empty = 59/599 by mode), name,
  comment typed; frequency, mode, power from the radio; time = when the
  callsign was first typed. POST /api/qso {key, station_profile_id,
  type:"adif", string}. Measured on 3.2.5: 201 created; duplicate → 400
  "abort" with messages[] "... Duplicate for <call><br>"; foreign station
  → 401 with reason; /api/qso/true is a dry run. ADIF lengths count
  characters (Wavelog parses with mb_substr).
- Settings: URL, read+write API key, radio name, station location (loaded
  by "Test Wavelog": /api/version + /api/station_info/{key}).
- Wavelog refuses a QSO whose MY_GRIDSQUARE differs from the station
  location's locator ("Differing locator … SKIPPED", even for another
  subsquare of the same square). So QSOs carry no MY_GRIDSQUARE; the LOG tab warns when the
  radio's GPS locator differs from the station location's.
- HTTP goes over Android's default network (not bound to the radio's Wi-Fi);
  cleartext allowed for self-hosted Wavelog on the LAN.
- Tests: `logbook/WavelogClientTest` against `FakeWavelog` (answers like
  Api.php: 401 bad key, 403 read-only key, dupes), `QsoTest` (ADIF).
  HttpURLConnection is not in streaming mode: on the JDK a 401 then loses
  its body (Wavelog's reason). Real check: a throwaway Wavelog
  in docker (wavelog + mariadb), table `cat` shows what arrived.

## Debugging

`adb logcat -s 705/link 705/control 705/civ 705/audio 705/rig 705/service`.
In-app: Diagnostics (counters, log, raw CI-V, "Run probe"), Guided radio
test (13 steps: readout, knob broadcasts, USB readout, PTT where TX not
allowed, real PTT with confirm, supply, RF power scale, power off/on from
app, POWER button off/on; notes; saves to Downloads).
