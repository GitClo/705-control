# IC-705 over the network: protocol notes

What 705 Control relies on, written down as facts. The code in `lan/`,
`civ/` and `rig/` is written from these notes.

Sources: the packet layouts and CI-V command table that wfview/wfweb
worked out, and logs from a real IC-705 over LAN (2026-11) taken with the
app's radio test.

## 1. Transport

The radio runs Icom's "RS-BA1" server: three UDP streams, each with its own
port on both sides.

| Stream  | Radio port              | Carries                    |
|---------|-------------------------|----------------------------|
| control | 50001 (configurable)    | login, token, stream setup |
| CI-V    | told by the radio, 50002 | CI-V frames               |
| audio   | told by the radio, 50003 | 16 bit PCM, both ways     |

All multi-byte fields are little-endian unless marked **BE**.

### 1.1 Common header (16 bytes, every packet)

| Off  | Size | Field                                    |
|------|------|------------------------------------------|
| 0x00 | 4    | total packet length                      |
| 0x04 | 2    | type                                     |
| 0x06 | 2    | sequence number                          |
| 0x08 | 4    | sender id                                |
| 0x0c | 4    | receiver id                              |

Our id: `(third IPv4 octet << 8 | fourth octet) << 16 | local UDP port`.
The radio's id comes from its "I am here".

A packet of exactly 16 bytes is a *control packet*; its type says what it is:

| Type | Meaning                                                        |
|------|----------------------------------------------------------------|
| 0x00 | idle / data (keeps the sequence going)                         |
| 0x01 | retransmit request for `seq`                                   |
| 0x03 | are you there? (seq 0)                                         |
| 0x04 | I am here (radio → us)                                         |
| 0x05 | disconnect                                                     |
| 0x06 | are you ready? (us, seq 1) / I am ready (radio)                |

### 1.2 Discovery

Per stream: send "are you there" every 500 ms until "I am here" arrives,
take the radio's id from it, send "are you ready", wait for "I am ready".

### 1.3 Sequence numbers and retransmits

- Packets that may be asked for again ("tracked") carry an increasing
  sequence number from 1. We keep the last ~500 for retransmits.
- While nothing tracked went out for 100 ms, send an idle control packet
  (type 0, tracked).
- The radio asks for a lost packet with a control packet type 0x01, or with
  a longer type 0x01 packet listing 16 bit sequence numbers. Unknown ones
  are answered with an idle packet carrying that number.
- We watch the radio's tracked sequence numbers (type 0, seq ≠ 0). Gaps are
  asked for every 100 ms, each at most 4 times; a single one as a control
  packet type 0x01, several as one type 0x01 packet listing each number
  twice. More than 50 missing: forget them and start over.

### 1.4 Ping (21 bytes, type 0x07)

| Off  | Size | Field                          |
|------|------|--------------------------------|
| 0x10 | 1    | 0 = request, 1 = reply         |
| 0x11 | 4    | sender's time                  |

Both sides ping every 500 ms on every stream. Our pings use their own
sequence counter, which moves on when the reply with that number comes.
The radio's pings are answered with the same seq and time, reply = 1.

### 1.5 Control stream: login

Packets 0x40 and larger share this block after the header:

| Off  | Size | Field                                   |
|------|------|-----------------------------------------|
| 0x10 | 4 BE | payload size (length − 0x10)            |
| 0x14 | 1    | 1 = request, 2 = reply                  |
| 0x15 | 1    | request type                            |
| 0x16 | 2 BE | inner sequence (ours starts at 0x30)    |
| 0x1a | 2    | token request id (random, ours)         |
| 0x1c | 4    | token (from the login reply)            |

**Login** (0x80 bytes, request type 0x00, after "I am ready"):
user name at 0x40 (16), password at 0x50 (16), both obfuscated as in 1.8;
client name at 0x60 (16), plain text. The radio shows the client name as
the connected computer.

**Login reply** (0x60 bytes): error at 0x30 (`0xfeffffff` = wrong user or
password), connection type at 0x40 (text, e.g. `FTTH`), token at 0x1c.

**Token** (0x40 bytes, request type: 0x02 confirm, 0x05 renew, 0x01 remove):
token request id and token as above, `0x0798` BE at 0x24.
Confirm right after login, renew every 60 s, remove when logging out.
Renewal reply (reply 2, type 5): response at 0x30, 0 = fine,
`0xffffffff` = rejected; then take the radio id (0x08), token request id
(0x1a) and token (0x1c) from it and ask for the streams again.

**Capabilities** (0x42 + n × 0x66 bytes): number of radios BE at 0x40,
then one 0x66 byte record per radio:

| Off  | Size | Field                                              |
|------|------|----------------------------------------------------|
| 0x00 | 16   | radio GUID, or: 0x07 = `0x8010` and MAC at 0x0a     |
| 0x10 | 32   | radio name (`IC-705`)                              |
| 0x30 | 32   | audio device name                                  |
| 0x52 | 1    | CI-V address (`0xa4`)                              |
| 0x55 | 2    | TX sample rates; > 1 means TX audio is possible    |

**Connection info** (0x90 bytes, radio → us): busy at 0x60 (4), name of the
connected computer at 0x64 (16), its IP at 0x84. The radio sends it
again when something changes.

**Stream request** (0x90 bytes, request type 0x03, when not busy):

| Off  | Size | Field                                               |
|------|------|-----------------------------------------------------|
| 0x20 | 16   | radio GUID, or `0x8010` at 0x27 and the MAC at 0x2a |
| 0x40 | 32   | radio name                                          |
| 0x60 | 16   | user name, obfuscated                               |
| 0x70 | 1    | RX audio on                                         |
| 0x71 | 1    | TX audio on                                         |
| 0x72 | 1    | RX codec (0x04 = 16 bit PCM)                        |
| 0x73 | 1    | TX codec                                            |
| 0x74 | 4 BE | RX sample rate                                      |
| 0x78 | 4 BE | TX sample rate                                      |
| 0x7c | 4 BE | our CI-V UDP port                                   |
| 0x80 | 4 BE | our audio UDP port                                  |
| 0x84 | 4 BE | TX audio buffer, ms                                 |
| 0x88 | 1    | 1                                                   |

**Status** (0x50 bytes, radio → us): error at 0x30, disconnected flag at
0x40, CI-V port BE at 0x42, audio port BE at 0x46.
- error `0xffffffff` before the streams are open: request refused
- error 0 and flag 1: the radio closed the connection
- otherwise, first time: streams granted, ports as given; but ports 0
  (measured right after the radio dropped an old session of ours) are no
  grant: log in again

### 1.6 CI-V stream

**Open/close** (0x16 bytes): `c0 01` at 0x10, our CI-V sequence BE at 0x13,
0x04 = open / 0x00 = close at 0x15. Sent after "I am ready", repeated
every 100 ms until data arrives, and again whenever data stops for 2 s.

**Data** (0x15 + n bytes): `0xc1` at 0x10, n at 0x11, our CI-V sequence
BE at 0x13, then the CI-V frame(s). Incoming data is accepted when
0x15 + n equals the packet length.

### 1.7 Audio stream

Header 0x18 bytes: at 0x10 `0x0080` (or `0x9781` for a 0xa0 byte chunk),
audio sequence BE at 0x12, length BE at 0x16, then 16 bit little-endian
mono PCM, at most 1364 bytes per packet. Incoming packets shorter than
0x20 bytes or of type 0x01 aren't audio.

### 1.8 User name and password obfuscation

Each character (at most 16): `p = ascii + position`; if `p > 126` then
`p = 32 + p % 127`; the byte sent is `TABLE[p]` (table in `Credentials`).

### 1.9 Logging out

CI-V close packet, token remove (sent twice: the socket closes right
after, a lost packet leaves the session on the radio for about a minute),
then a disconnect control packet on every stream.

A session not logged out stays on the radio for roughly 40–60 s. Logging
in meanwhile works, but the connection info says busy with our client
name, and no streams are granted until the radio drops the old session.
Sometimes the radio does not answer at all for about a minute instead.
The first stream request right after the old session is gone may be
refused; the next connection attempt works.

Even when the radio then grants the streams (connection info not busy),
the new session may be deaf: scope data comes, but the radio ignores
every CI-V frame we send, with no echo at all, for minutes. Only a clean
logout and a new login cures it (measured 2026-11-28, three times after
the app was killed; wfweb with controller `e1` and we with `e0` behave
the same). The app treats 3 s without an echo of, or an answer to, its
own frames right after connecting as this state and logs in again
(wfweb's virtual rig answers but never echoes). Later in a session the
radio may not answer for a few seconds (lost Wi-Fi packets: it asks for
many of ours again) and then carries on; that is not this state.
Once (2026-11-29, right after stopping a scan; not reproduced) a running
session stopped all CI-V output, scope included, for minutes while the
control and audio streams went on; a new login cured it. The app logs in
again after 40 commands in a row without echo or answer (~12 s).

## 2. CI-V

Frame: `FE FE <to> <from> <cmd> [sub] [data…] FD`. Radio `0xa4`,
controller `0xe0`. `FB` = OK, `FA` = refused. Frames to `00` are
transceive broadcasts (the radio changed something by itself).

Encodings:
- frequency: 5 bytes BCD, least significant first (`00 40 07 14 00` =
  14.074000 MHz)
- level: 4 BCD digits in 2 bytes, 0000–0255
- small numbers: 1 byte, 2 BCD digits

### 2.1 Commands used

| Cmd       | What                                             |
|-----------|--------------------------------------------------|
| 00 / 03   | frequency (broadcast / read)                     |
| 01 / 04   | mode + filter (broadcast / read)                 |
| 05        | set frequency                                    |
| 06        | set mode + filter                                |
| 07 00/01  | VFO A / B; 07 A0 A=B; 07 B0 swap                 |
| 07 / 08   | 07 alone: VFO mode; 08 alone: memory mode; 08 A0 gg gg: memory group (0100 = call channels); 08 cc cc: channel |
| 0C / 0D   | duplex offset (read / set)                       |
| 0F        | split / duplex (00 off, 01 split, 10/11/12 simplex/DUP−/DUP+) |
| 11        | attenuator (00 / 20 dB)                          |
| 14 xx     | levels: 01 AF, 02 RF, 03 SQL, 06 NR, 07/08 PBT, 0A RF power, 0B mic, 0C key speed, 0D notch, 0E comp, 12 NB, 15 monitor, 16 VOX |
| 15 xx     | meters: 01 squelch open, 02 S, 07 overflow, 11 Po, 12 SWR, 13 ALC, 14 COMP, 15 Vd, 16 Id |
| 16 xx     | functions: 02 preamp, 12 AGC, 22 NB, 40 NR, 41 auto notch, 44 COMP, 45 monitor, 46 VOX, 47 break-in, 48 manual notch, 50 dial lock, 5D tone squelch function |
| 17        | send CW text (up to 30 chars); 17 FF stops       |
| 18 00/01  | power off / on                                   |
| 19 00     | transceiver ID                                   |
| 1A 01     | band stacking register (band, register 01 = latest) |
| 1A 03     | filter width index                               |
| 1A 00     | memory contents: group gg gg, channel cc cc, then the record |
| 1A 06     | data mode + filter                               |
| 1B 00/01  | repeater tone / TSQL tone frequency              |
| 1C 00     | PTT                                              |
| 1C 01     | antenna tuner (AH-705)                           |
| 1C 03     | transmit frequency (read)                        |
| 21 00/01  | RIT                                              |
| 23 00     | GPS position (the radio's own GPS)               |
| 25 00/01  | frequency of the selected / other VFO            |
| 26 00     | mode, data, filter of the selected VFO           |
| 27 00     | scope data                                       |
| 27 10/11  | scope on / data output on                        |
| 27 14..1A | scope mode, span, hold, ref, speed (with 00 = main receiver) |

Modes: 00 LSB, 01 USB, 02 AM, 03 CW, 04 RTTY, 05 FM, 06 WFM, 07 CW-R,
08 RTTY-R, 17 DV.

Filter width (1A 03): SSB/CW index 0–9 = 50–500 Hz in 50 Hz steps,
10–40 = 600–3600 Hz in 100 Hz steps; AM index n = (n + 1) × 200 Hz.

Scope data over LAN comes as one frame per sweep, "part 1 of 1":
`27 00 00 <part> <parts> <mode> <f1 5B> <f2 5B> <out of range> <pixels…>`;
in center mode f1 is the centre and f2 the half span.

### 2.2 Measured IC-705 behaviour

- **Echo:** the radio sends every frame we send back to us, on or off.
- **Refusals while on:** in FM, `1A 03` (filter width) and `14 07`/`14 08`
  (PBT) get FA. `1C 01` gets FA without an AH-705.
- **Standby** (after `18 00`, slow red LED): the network stays up, every
  command gets echo + FA. `18 01` switches it on: OK after ~2.8 s,
  frequency answers after ~5 s. The frequency read (`25 00`) is answered
  in every mode, so a refused frequency read means standby.
- **Off with the POWER button:** about 5 s later the radio closes the
  connection (status: disconnected) and stops answering. It can only be
  switched on by hand; after that the network is back in ~12–20 s.
- **PTT:** `1C 00` reads 1 also where the radio refuses to transmit (WFM,
  out of band); then Po (`15 11`) and Id (`15 16`) stay 0. Real TX at
  0.4 W, FM, 432.6 MHz: Po 16, Id 38.
- **Supply:** Vd (`15 15`) 114…111 on the BP-272 pack = 7.6…7.4 V with
  the scale 0 V at 0, 5 V at 75, 16 V at 241. USB charging can't be told
  apart from the battery. 5 W max on the battery, 10 W on 13.8 V.
- **RF power `14 0A`:** 0–255 is 0–100 % of 10 W, also on the battery:
  there the radio greys out 75 and 100 % on its display but still accepts
  and reads back 191 and 255 (measured 2026-11-29); the output stays at
  5 W. 0 % gave 0.1 W on the Po meter.
  With "Charging (Power ON)" on and USB plugged in, Vd read 6.7–6.8 V,
  the same as the radio's own display.
- **Latency:** answers come 20–40 ms after the command over home Wi-Fi.
- **Scan (`0E`)** over LAN: `0E 01` (programmed scan) gets OK and the
  radio scans between its program scan edges (here 446.0–446.2 MHz, set
  in the radio); `0E 00` gets OK and stops it. The VFO stays where the
  scan stopped.
- **Squelch status `15 01`** (00 closed / 01 open) answers in ~10 ms.
  Tuning onto a carrier, it reads open 80–100 ms after the frequency set;
  tuning away, closed after 90–150 ms. An S9+ carrier (S-meter 164) did
  not open the channels 12.5 kHz next to it. The app's software scan
  builds on this (110 ms per channel plus the reads, ~7 channels/s).
- **GPS position `23 00`** (measured 2026-11-29, fix indoors): 27 bytes
  after `23 00`, BCD, most significant first:
  latitude `DD MM mm mm NS` (degrees; minutes MM.mmmm; 01 = north),
  longitude `0D DD MM mm mm EW` (01 = east), altitude `00 22 76 00`
  (read as 0227.6 m, last byte presumably the sign; not used), course
  `03 28` (328°), speed `00 00 29` (2.9 km/h, GPS noise at rest), UTC
  date and time `20 26 11 29 15 23 46`. The app uses only latitude and
  longitude (Maidenhead locator). GPS switched off in the radio: the
  answer is `23 00 FF` (measured); the app then shows no locator. Zeros
  are taken as no fix (not measured).
- **Repeater: offset and tone** (measured 2026-12-24, FM 145.5 MHz):
  `0C` answers 3 bytes BCD in 100 Hz, least significant first
  (`00 60 07` = 7.6 MHz; `00 06 00` = 60 kHz); `0D` takes the same.
  With 7.6 MHz and DUP− `1C 03` read 137.900 MHz, with DUP+ 153.100 MHz.
  Tones `1B 00` (TONE) and `1B 01` (TSQL) are 3 bytes BCD in tenths of a
  Hz, most significant first (`00 08 85` = 88.5 Hz, `00 07 70` = 77.0 Hz);
  the radio keeps the two apart, the app sets both. `16 5D`: 00 off,
  01 TONE, 02 TSQL (DTCS variants above, not used); setting it switches
  `16 42` (tone) and `16 43` (TSQL) along. Set in call channel mode, the
  call channel's stored record (`1A 00 01 00 00 00`) did not change.
- **Memory and call channels** (measured 2026-12-24): `08` alone selects
  memory mode (the frequency then reads `FF` on an empty channel), `07`
  alone VFO mode. `08 A0 01 00` + `08 00 00` selects call channel 144 C1.
  In call channel mode `25 00` and `25 01` both read the channel's
  frequency. `1A 00 01 00 00 00` read C1: 145.500 MHz FM, name "FM Call
  CH"; empty memories answer `1A 00 gg gg cc cc FF`. There is no read
  for "which mode is on" found yet.
- **LAN audio level** (FM, measured 2026-11-29): with the squelch closed
  the radio sends exact zeros. Not changed by the AF gain (`14 01`; 0 %
  still gives full LAN audio). Received speech came at about -48 dBFS
  RMS (peaks -30), an unmodulated carrier at -59 dBFS, the squelch noise
  burst when a carrier drops at -18 dBFS with peaks near 0 dB.
