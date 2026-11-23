# 705 Control

Android app for controlling an Icom IC-705 over Wi-Fi through the radio's
built-in network server. Native, no PC, no WebView.

Author: Matej Socháň

## Features

- Frequency: drag the digits, type it in, tuning dial with fling, tap or
  drag in the waterfall, tuning step
- Spectrum and waterfall from the radio's scope (center/fixed/scroll, span,
  speed, reference, hold)
- Modes, data mode, filters, filter width, PBT
- Bands through the radio's band stacking registers, VFO A/B, A=B, swap,
  split, duplex
- Receive: AF, RF, squelch, preamp, attenuator, AGC, NB, NR, notches
- Transmit: power in % and watts (5 W on the battery, 10 W on 13.8 V),
  microphone gain, compressor, VOX, monitor, PTT with the phone's microphone
- TX shown only when the radio really transmits (power out or TX current),
  so a refused PTT (WFM, out of band) is shown as refused
- Antenna tuner controls only when an AH-705 answers
- CW: keyer speed, break-in, text sent by the radio's keyer
- S-meter, Po/SWR/ALC while transmitting, supply voltage
- Receive audio with the screen off, volume and mute
- Power off and on over the network; standby is recognized
- Onboarding, diagnostics (log, counters, raw CI-V), guided radio test that
  saves a log to Downloads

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
             RadioSession (link + rig + audio of one connection)
rig/         Rig: command queue, polling, state, power and TX detection
radio/       what an IC-705 is: commands, modes, levels, bands, meter scales
civ/         CI-V frames and BCD
lan/         the radio's network protocol: UDP sessions, login, CI-V and audio streams
audio/       receive audio to the speaker, microphone to the radio
radiotest/   guided radio test
app/         Application, settings, crash reports
log/         diagnostics log
```

`lan`, `civ`, `radio` and `rig` are plain Java (no Android classes), so they
run in unit tests on a PC.

Threads:
- `lan`: one event loop thread per connection does all protocol work;
  each socket has a receive thread that only hands packets to it.
- `rig`: `Rig` is a monitor (all public methods synchronized); a timer
  thread sends commands and polls. The UI reads immutable snapshots.
- UI on the main thread; the service posts every callback there.

The protocol, the CI-V commands and how the IC-705 really behaves
(standby, refusals, PTT, voltages) are written down in
[docs/PROTOCOL.md](docs/PROTOCOL.md).

## Building

Android Studio: open the folder, it sets up Gradle (let it update the
Android Gradle plugin if it asks). Release builds read the signing key from
the environment: `KEYSTORE`, `KEY_ALIAS`, `KEY_PASS`.

Without Gradle (aapt, javac, d8 or dx, apksigner):

```sh
ANDROID_JAR=$ANDROID_HOME/platforms/android-36/android.jar \
KEYSTORE=~/keys/705-control.jks KEY_PASS=... ./build.sh
```

aapt 1 can't read the API 36 resource table; point `RES_JAR` at an API 34
`android.jar` then.

Keep the keystore safe: updates must be signed with the same key.

## Tests

`app/src/test`: CI-V and BCD, the obfuscation, sequence tracking, the state
decoder with frames from real IC-705 logs, the scope assembler, and `Rig`
against a fake radio that answers like the measured IC-705.

`VirtualRigTest` runs the whole stack against wfweb's virtual rig
(`virtualrig --rigs 2 --civ a4 --control-port 0`) when `VIRTUAL_RIG` is set
to its address.

## Debugging

`adb logcat -s 705/link 705/control 705/civ 705/rig 705/audio 705/service`,
or the Diagnostics screen in the app (Settings › Diagnostics). Settings ›
Guided radio test walks through the radio's behaviour and saves a log.
