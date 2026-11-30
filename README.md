# 705 Control

Android app for controlling an Icom IC-705 over Wi-Fi through the radio's
built-in network server. Native, no PC, no WebView.

Author: Matej Socháň

## Features

- Frequency: drag the digits, a keypad screen to type it in, tuning dial
  with fling, tap or drag in the waterfall, tuning step
- Spectrum and waterfall from the radio's scope (center/fixed/scroll, span,
  speed, reference, hold)
- Modes, data mode, filters, filter width, PBT
- Bands through the radio's band stacking registers, with band edges and
  defaults of the IARU region (1, 2 or 3); VFO A/B, A=B, swap, split, duplex
- Software scan of the band: stops where the squelch opens, resumes when
  it closes; "voice only" skips carriers, data and noise
- Voice detection in the receive audio (Silero VAD model, on the phone)
- Receive: AF, RF, squelch, preamp, attenuator, AGC, NB, NR, notches
- Recording the receive audio to WAV in Downloads
- Transmit: power in % and watts (5 W on the battery, 10 W on 13.8 V),
  microphone gain, compressor, VOX, monitor, PTT with the phone's microphone
- TX shown only when the radio really transmits (power out or TX current),
  so a refused PTT (WFM, out of band) is shown as refused
- Antenna tuner controls only when an AH-705 answers
- CW: keyer speed, break-in, text sent by the radio's keyer
- Wavelog: Live QSO (frequency, mode, power like WaveLogGate) and logging
  QSOs from the LOG tab
- Position from the radio's GPS as a Maidenhead locator in the top bar
- S-meter, Po/SWR/ALC while transmitting, supply voltage
- Receive audio with the screen off, volume and mute
- Power off and on over the network; standby is recognized
- Onboarding, diagnostics (log, counters, raw CI-V), guided radio test that
  saves a log to Downloads

## Install

Download the APK from the
[Releases](../../releases) page and open it on the phone (allow installs
from the browser or file manager when Android asks).

- Android 10 or newer, 64-bit ARM phone (practically every phone since 2019)
- A network path from the phone to the radio: the same Wi-Fi, the radio's own
  access point, or from anywhere else (VPN, port forwarding). The radio uses
  three UDP ports, set in WLAN Set › Remote Settings: control, serial (CI-V)
  and audio, 50001–50003 by default

## Radio setup

IC-705: MENU › SET › WLAN Set

- Connection Type: Station (home Wi-Fi) or Access Point (radio at 192.168.59.1)
- Remote Settings › Network Control: ON
- Remote Settings › Network User1 ID and Password: the same in the app

Switching the radio on from the app works from standby (after switching
it off from the app). After the POWER button it has to be switched on by hand.

## How it's built

```
ui/          screens; panels/ = the control tabs, views/ = frequency, meter, scope, dial
service/     RadioService (foreground, Wi-Fi and wake locks, reconnecting),
             RadioSession (link + rig + audio of one connection), voice
             monitor, Wavelog link
rig/         Rig: command queue, polling, state, power and TX detection, scan
radio/       what an IC-705 is: commands, modes, levels, bands, meter scales
civ/         CI-V frames and BCD
lan/         the radio's network protocol: UDP sessions, login, CI-V and audio streams
audio/       receive audio to the speaker, microphone to the radio, recording
dsp/         resampler
vad/         voice detection: Silero model (ONNX Runtime) and classic cues
logbook/     Wavelog API, QSOs as ADIF
radiotest/   guided radio test
app/         Application, settings, crash reports
log/         diagnostics log
```

`lan`, `civ`, `radio`, `rig`, `dsp`, `vad`, `logbook` and `log` are plain
Java (no Android classes), so they run in unit tests on a PC.

Threads:
- `lan`: one event loop thread per connection does all protocol work;
  each socket has a receive thread that only hands packets to it.
- `rig`: `Rig` is a monitor (all public methods synchronized); a timer
  thread sends commands and polls. The UI reads immutable snapshots.
- UI on the main thread; the service posts every callback there.

The protocol, the CI-V commands and how the IC-705 really behaves
(standby, refusals, PTT, voltages, squelch timing) are written down in
[docs/PROTOCOL.md](docs/PROTOCOL.md); the UI design system in
[docs/DESIGN.md](docs/DESIGN.md).

## Building

Gradle (wrapper 9.9, Android Gradle plugin 9.5): `./gradlew assembleDebug`,
`./gradlew test`. Android Studio opens the folder as it is. Release builds
read the signing key from the environment: `KEYSTORE`, `KEY_ALIAS`,
`KEY_PASS`; keep the keystore safe, updates must be signed with the same key.

Dependencies: ONNX Runtime (MIT) for the voice model; the Silero VAD model
(MIT) is in the assets. Only arm64 native code is packaged.

## Tests

`app/src/test`: CI-V and BCD, the obfuscation, sequence tracking, the state
decoder with frames from real IC-705 logs, the scope assembler, band edges
per region, the scanner, `Rig` against a fake radio that answers like the
measured IC-705, the resampler, WAV writing, voice detection on a speech
sample, the Wavelog client against a fake Wavelog, ADIF records and the
frequency keypad.

`VirtualRigTest` runs the whole stack against wfweb's virtual rig
(`virtualrig --rigs 2 --civ a4 --control-port 0`) when `VIRTUAL_RIG` is set
to its address.

## Debugging

`adb logcat -s 705/link 705/control 705/civ 705/rig 705/audio 705/service 705/voice 705/wavelog`,
or the Diagnostics screen in the app (Settings › Diagnostics). Settings ›
Guided radio test walks through the radio's behaviour and saves a log.

## License

[PolyForm Noncommercial 1.0.0](LICENSE): free for personal, amateur radio,
research and other noncommercial use; commercial use needs the author's
permission. Third-party components and their licenses:
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
