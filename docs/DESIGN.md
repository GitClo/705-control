# Design System: 705 Control — Field Instrument

The UI of the 705 Control Android app (remote control of a portable HF/VHF/UHF
transceiver over Wi-Fi). Sizes are Android dp/sp; on the Stitch mobile canvas
1 dp = 1 px.

## 1. Visual Theme & Atmosphere

A piece of radio equipment, not a SaaS dashboard. Graphite panel, one warm
amber backlight color, silk-screened uppercase labels, keys with indicator
lamps. Used at night in a shack and outdoors on a phone held in one hand,
often while listening rather than looking: everything that changes state must
read at a glance, and the frequency is always the loudest thing on screen.

Principles:
- **One hero**: the frequency readout. Everything else is quieter.
- **Three control kinds that never look alike**:
  1. *Select one* (mode, band, filter, AGC, span…) → segmented keys; the
     selected key is solid amber.
  2. *On/off* (NB, NR, COMP, VOX, split, scope hold, voice only…) → function
     keys with a small round indicator lamp; lamp lit amber when on.
  3. *Action* (start scan, send CW, VFO A/B, A=B, reset PBT, record) → plain buttons
     with an icon or verb, neutral fill; a running action (scanning,
     recording) turns into its own "stop" button with the status color.
- **Color has meaning**: amber = selected/active, red = transmitting or
  recording, green = receiving a signal / voice detected. Nothing decorative.
- **Calm density**: grouped in cards, generous 48 dp touch targets, no
  floating pills, no gradients, no glow, no badge dots.

## 2. Color Palette & Roles

### Foundation (warm-neutral graphite)
- **Panel Black (`#0F1012`)**: screen background.
- **Graphite (`#181A1D`)**: cards and the VFO display.
- **Raised Graphite (`#22252A`)**: keys at rest, slider tracks, fields.
- **Hairline (`#30343A`)**: 1 dp dividers and key outlines.

### Accent & Interactive
- **Backlight Amber (`#FFB547`)**: selected segment fill (text `#1A1206` on it),
  lit lamps, active tab underline, slider thumb and fill, focus.
- **Dim Amber (`#3A2C14`)**: background of a lit function key (with amber
  text), subtle and readable.

### Text
- **Display White (`#F2F2EF`)**: frequency, values, key labels.
- **Label Grey (`#A3A8AF`)**: control labels, secondary readouts.
- **Silk Grey (`#6E747C`)**: uppercase section labels, hints, units.

### Status
- **Transmit Red (`#FF4B3E`)**: TX badge, PTT while transmitting, REC.
- **Receive Green (`#4FD68B`)**: S-meter fill, squelch open, VOICE badge.
- **Caution (`#FFB547`)**: same as amber; scan HOLD.
- **Fault (`#FF8A80`)**: errors in the connect card.

## 3. Typography Rules

System sans (Roboto) everywhere; numbers with tabular figures.

- **Frequency**: Roboto Light/Regular 52–56 sp, tabular, `-0.01em`, Display
  White. Group separators as thin dots; the last 3 digits (Hz) at 70 % size
  and Label Grey.
- **Readout**: 15 sp medium tabular (VFO B, slider values, S-meter value).
- **Tab label**: 14 sp medium uppercase, `0.04em` tracking.
- **Section label**: 11 sp medium uppercase, `0.1em` tracking, Silk Grey —
  like the printing on a front panel.
- **Control label**: 15 sp regular, Label Grey.
- **Key label**: 14 sp medium, single line, never truncated (keys size to fit;
  grids pick column counts so the longest label fits, e.g. "RTTY-R").
- **Hint**: 12 sp regular, Silk Grey, max 2 lines.

## 4. Component Stylings

- **Top bar** (56 dp): connection lamp (green/amber/red 8 dp dot), radio name
  15 sp medium + supply line 12 sp Label Grey; icon buttons speaker, settings,
  power (48 dp, no background).
- **VFO display card**: Graphite, 12 dp radius, 16 dp padding. Row 1: mode
  and filter as readout text ("FM · FIL1 · 15 kHz"), status badges on the
  right (TX red, REC red, SCAN/HOLD amber outline, VOICE green), all 20 dp
  tall, 4 dp radius, 11 sp bold uppercase. Row 2: frequency hero. Row 3: VFO B
  readout left, S-meter right.
- **S-meter**: thin 6 dp bar, green fill, scale labels 10 sp Silk Grey, value
  ("S9+20") as Readout.
- **Scope**: edge to edge, no card. Spectrum line Display White at 80 %,
  waterfall blue→yellow, tuned frequency marker Backlight Amber 1.5 dp,
  frequency labels 11 sp on a dark 70 % plate.
- **Tuning strip** (52 dp): step key (segmented look, shows "2.5 kHz") +
  ruler dial with amber center line.
- **Tabs**: fixed row, all eight visible: MODE · BAND · MEM · RX · TX · SCOPE ·
  CW · LOG. Each is its label plus an equal share of the spare width, so the
  gaps between labels are even. Text tabs 14 sp, 48 dp tall, active = Display
  White text + 3 dp amber underline, inactive = light grey `#C8CCD1`.
- **Panel sheet** (phone): a tab slides its panel up over the scope, Panel
  Black with 16 dp top corners, a hairline edge and a small grabber, 85 % of
  the scope's height; the rest of the scope is dimmed (60 % black). The same
  tab, the dimmed scope or Back closes it; the tab is underlined only while
  its sheet is open.
- **Card / group**: Graphite, 12 dp radius, 16 dp padding, 8 dp between cards;
  section label at the top inside the card.
- **Segmented keys** (select one): a row or grid of Raised Graphite keys,
  44 dp tall, 8 dp radius, 6 dp gaps; selected = Backlight Amber fill with
  dark text. Unavailable = 40 % opacity.
- **Function key** (on/off): Raised Graphite, 44 dp, 8 dp radius, label
  left-aligned with an 8 dp lamp on its left; off = lamp hollow Hairline ring,
  label Label Grey; on = Dim Amber background, lamp solid amber, label amber.
- **Switch row** (on/off with explanation): label 15 sp + hint 12 sp on the
  left, switch on the right (amber track when on). Used where a toggle needs
  words (e.g. "Voice only — skip carriers, data and noise").
- **Action button**: Raised Graphite with 1 dp Hairline, 44 dp, 8 dp radius,
  label Display White; a primary action (Start scan, Send) can be Backlight
  Amber. Running state: becomes "Stop …" with Transmit Red outline/text or
  Amber, plus a status line ("Scanning 144.000–146.000 · 12.5 kHz").
- **Slider row**: label (88 dp column) · track (4 dp, Raised Graphite, amber
  fill, 20 dp amber thumb) · value right-aligned (72 dp, Readout).
- **PTT bar**: bottom, 64 dp, full width minus 16 dp margins, 16 dp radius.
  Idle: Raised Graphite with Hairline outline, "PTT" 18 sp medium. Pressed /
  transmitting: Transmit Red fill, white text "TX". TUNE key on its left
  (96 dp, outline) when a tuner exists.
- **Text field**: Raised Graphite, 8 dp radius, 48 dp, 1 dp amber edge on
  focus, 2 dp Transmit Red edge while its content is wrong (e.g. a report).
- **Keypad** (frequency entry): 3 x 4 keys 64 dp tall, light 28 sp digits,
  backspace icon; unit keys MHz / kHz as select keys; Clear (outline) and
  Done (amber), down where the thumb is.

## 5. Layout Principles

- 4 dp grid; screen margins 16 dp; card padding 16 dp; gaps 6–8 dp.
- Phone (narrower than 600 dp). Vertical order: top bar → VFO card →
  scope (flexible, takes the rest) → tuning strip → tabs → PTT bar. Panels
  open as a sheet over the scope; tuning, tabs and PTT stay visible.
- Wide (600 dp and more: open fold, tablet, phone turned): two equal
  columns split by a hairline. Left: top bar, VFO card, transmit meter card
  (Po, SWR, ALC always shown), scope, tuning strip. Right: tabs, the panel
  (always open, scrolls), PTT bar.
- Tab content scrolls; the PTT bar and tabs never move.
- Touch targets ≥ 44 dp tall; nothing that the radio transmits with sits
  next to a frequently tapped control.
- Show only state the radio reports. The radio doesn't say which VFO is in
  use, so VFO A / VFO B are action buttons, not keys with a selection.

## 7. In the code

`ui/Controls.java` builds the tab content: `card`, `row`, `keys` (select
one), `switches` (on/off with lamp), `button` + `showRunning` (actions),
`switchRow`, `slider`. Colors in `res/values/colors.xml` use the names
above (`bg`, `card`, `raised`, `hairline`, `amber`, `amber_dim`, `text`,
`text_label`, `text_silk`, `tx_red`, `rx_green`, `fault`). Designs were drafted
in Google Stitch (project "705 Control — redesign").

## 6. Design System Notes for Stitch Generation

- **Atmosphere keywords**: field instrument, radio front panel, graphite and
  amber backlight, silk-screen uppercase labels, indicator lamps, calm,
  dense but legible, dark mode only.
- **Colors**: Panel Black `#0F1012`, Graphite `#181A1D`, Raised Graphite
  `#22252A`, Hairline `#30343A`, Backlight Amber `#FFB547`, Display White
  `#F2F2EF`, Label Grey `#A3A8AF`, Silk Grey `#6E747C`, Transmit Red
  `#FF4B3E`, Receive Green `#4FD68B`.
- **Component prompts**:
  - "Segmented key grid, 44 px keys, 8 px radius, selected key solid amber
    #FFB547 with near-black text, others #22252A with light grey text."
  - "Function key with a small round indicator lamp on the left: off = grey
    ring, on = solid amber lamp, amber label, dark amber #3A2C14 background."
  - "Fixed text tab row with uppercase labels and a 3 px amber underline on
    the active tab."
