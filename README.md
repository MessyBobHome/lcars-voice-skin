# LCARS

A [Kiosk Satellite](https://kiosksatellite.com) voice skin and screensaver that turns your kiosk into a Star Trek computer console. When you talk to the assistant, the screen becomes an LCARS panel, with your question, the answer, meters that follow the voice and status buttons that light up as it listens, thinks and responds. When the kiosk is idle, the console can show the time, the stardate and a sensor sweep or the weather.

> **🤖 AI disclosure:** This plugin was developed with substantial help from AI (Anthropic's Claude), which wrote most of the code, documentation and artwork under my direction. Please review it before installing, and report any issues you find.

![LCARS answering a question: lilac, blue, red and orange elbows framing the question and answer, with bracket meters and a readout block](assets/voice-skin.webp)

Built for the Echo Show 8 (1280×800), but it works on other Kiosk Satellite devices too, landscape or portrait.

## Installation

### Community Plugins (Recommended)

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=MessyBobHome/lcars-voice-skin)

Use the button, or search for `LCARS` in **Settings > Plugin Manager > Browse plugins**.

### Manual

1. In Kiosk Satellite, open **Settings > Plugin Manager** and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/MessyBobHome/lcars-voice-skin` and choose **Preview**.
3. Choose **Trust and install**, then turn **LCARS** on.

### Optional: LLM Tool Call Helper

[![Open LLM Tool Call Helper in HACS.](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=MessyBobHome&repository=llm-tool-call-helper&category=integration)

You don't need this. [LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper) is a small Home Assistant integration that lets LCARS know early when a picture or weather card is coming (see [Picture frames](#picture-frames)). Install it from HACS, restart Home Assistant, and add it under **Settings > Devices & services**. There's nothing to set up.

## Use it

- **Voice skin:** in **Voice Satellite > Appearance**, pick **LCARS** for either assistant.
- **Screensaver:** in **Screensaver > Screensaver mode**, pick **LCARS console (LCARS)**.

You can use either one or both.

### The voice skin

- **Full screen:** the full console. What you said goes on one line up top, and the answer below it. A long answer scrolls as it's spoken; touch it to stop the scroll and read at your own pace.
- **Docked:** a slim LCARS bar along the bottom, so the dashboard stays usable.

Set Kiosk Satellite's **Theme** to **Dark** so its own panels look right on the console. **Double tap** closes the turn, as usual.

### Picture frames

Kiosk Satellite shows weather, stock, image and video panels on the right side of the screen. LCARS makes room for them and draws an LCARS frame around each one, and the words always stay clear of them.

On its own, LCARS draws the frame when the panel arrives. **Draw picture frames early** (under Display) draws it sooner, while the answer is still being written:

- **LLM Tool Call Helper** (the default) uses the [optional helper](#optional-llm-tool-call-helper). Without the helper, it's the same as **Off**.
- **Conversation log** needs nothing installed, but needs admin access and downloads tens of KB each turn.

When LCARS knows early that no panel is coming, a long answer gets the whole width of the screen.

### The screensaver

The same console, with a big clock, the date, the stardate and the room. **Right panel** shows either a sensor sweep or the weather from a Home Assistant weather entity, with optional readings and a five-day forecast. It updates at most once a minute.

## Alerts

**Alert** puts the console on **Yellow**, **Red** or **Blue alert**: the frame pulses and the banner names the alert. It works on the skin and the screensaver.

You can set it in the plugin settings, or from Home Assistant. With **ESPHome** turned on in Kiosk Satellite, the kiosk gets an **LCARS Alert** select on its device page in Home Assistant. For example, an automation could set it to `Red alert` when a smoke detector goes off.

## Settings

Find them in **Settings > Plugin Manager > LCARS**. Changes show right away.

### Colors

| Setting | What it does |
| --- | --- |
| Color era | Classic, Nemesis Blue, Lower Decks, Lower Decks PADD, Picard or Voyager, from [thelcars.com's color guide](https://www.thelcars.com/colors.php). |
| Custom | Pick your own color for each part. |
| Follow Home Assistant | Takes the era from an entity (such as an `input_select`), so an automation can change it. |

### Text

**Answer font** is LCARS, Antonio or Atkinson Hyperlegible (easiest to read across a room).

Each part of the console has its own size slider: Answer, What you said, Tags and actions, Banner, Status word, Sidebar and buttons, Readout digits, Meter numbers, Docked bar, and the screensaver's clock, date and weather. Each one stops at the largest size that fits on an Echo Show 8.

### Display

| Setting | What it does |
| --- | --- |
| Banner shows | Custom text, the room or the device name. |
| Banner text | Can use `{room}`, `{device}`, `{stardate}` and `{time}`. |
| Room name | Leave empty to use the kiosk's area in Home Assistant. |
| Kiosk entity | Optional. Helps find the room if the device was renamed. |
| Computer name | The tag over the answer. |
| Stardate style | TNG or Continuous. See [Stardates](#stardates). |
| Clock format | 24-hour, 12-hour, or 12-hour without AM/PM. |
| Sidebar readings | Show Home Assistant values in the sidebar, like *WARP CORE 3.2 kW*. |
| Draw picture frames early | See [Picture frames](#picture-frames). |
| Tool call entity | The helper's entity, `sensor.llm_tool_call`. |
| Dim below | Dims the console when the room is darker than this many lux. 0 turns it off. |

### Labels

**Renamed labels** lets you change any label on the console, like the status buttons, the monitor captions or the alert banners.

### Animation

| Setting | What it does |
| --- | --- |
| Assistant animation speed | Speed of the decorative motion. 0 turns it off. |
| Screensaver animation speed | The same for the screensaver. 0 saves power. |
| Answer scroll speed | Raise it if the voice gets ahead of the words, lower it if the words get ahead of the voice. |
| Entrance | Slide up or Fade. |
| Frame rate | Auto steps down on slower devices. |

## Stardates

There's no official formula, so there are two styles:

- **TNG:** in the style of The Next Generation's five-digit stardates, moved back to the 21st century. 9 November 2026 is `16856.8`.
- **Continuous:** 1,000 a year counting from 1946, so 2026 is `80000.0` to `80999.9`.

## Privacy

LCARS makes no network requests of its own. It only reads what it needs from Kiosk Satellite and Home Assistant: the voice state and conversation, the light sensor, and the entities named in its settings. With **Draw picture frames early**, it also reads the helper's entity or the conversation log, only to pick the frame. Nothing is kept or sent anywhere. It adds two entities to the kiosk: the **Alert** select and a **Room light** sensor.

Capabilities it asks for:

- `voice.skin` and `voice.text` to be a voice skin
- `screensaver` to be a screensaver
- `overlay` to draw the console
- `host.read` to read the light sensor and Home Assistant entities
- `ha` to read the room, the weather forecast and the conversation log
- `entities` to add its two entities

## Using the official font, or your own

LCARS comes with [Antonio](https://github.com/googlefonts/antonioFont), a free font that's close to the show. The real thing is **Helvetica Ultra Compressed**, a paid font that can't be included here, but you can build LCARS with your own copy, or with any font you like.

> **⚠️ Only use a font you have the rights to.** Buy it from a licensed seller and make sure the license allows embedding it in an app. Never share the font file or a build that contains it.

1. Clone this repository.
2. Save your font as `assets/hud/fonts/lcars.otf` (or `.ttf` or `.woff2`).
3. [Build it](#build).
4. Install the ZIP from `dist/` with **Plugin Manager > Developer Tools > Install from ZIP**.

Updating from Community Plugins goes back to Antonio, so rebuild after each update. `.gitignore` keeps the font out of the repository.

## Build

You'll need Python 3, JDK 17 or newer, and the Android SDK (set `ANDROID_HOME` and `JAVA_HOME`).

```sh
python3 tools/test.py
python3 tools/build.py
```

The ZIP is saved to `dist/`. To preview the console in a browser, open `assets/hud/index.html?demo`. Changes are in [CHANGELOG.md](CHANGELOG.md).

## Credits

**LCARS** was created by Michael Okuda, the graphic designer behind Star Trek's computer screens, starting with Star Trek: The Next Generation. This console is a tribute to his work.

**Design.** LCARS Inspired Website Template designed & developed by Jim Robertus, [www.TheLCARS.com](https://www.thelcars.com), with modifications. The layout, colors, image frame, animations and alert pulse are adapted from his template and redrawn for Kiosk Satellite.

**Code.** Built on the structure of [Bladerunner visualiser](https://github.com/MozKaboom/bladerunner-voice-skin) by MozKaboom. The `sdk/` and `tools/` folders come from the [Kiosk Satellite plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins).

**Fonts.** [Antonio](https://github.com/googlefonts/antonioFont) and [Atkinson Hyperlegible](https://www.brailleinstitute.org/freefont/) (Braille Institute of America) are included under the SIL Open Font License. Their licenses are in `assets/hud/fonts`.

**Trademarks.** STAR TREK and related marks are trademarks of CBS Studios Inc. This is a fan project, not affiliated with or endorsed by CBS Studios Inc., Paramount or TheLCARS.com.

## License

- **Code** is [Apache-2.0](LICENSE).
- **The LCARS design** from TheLCARS.com stays under [TheLCARS.com's license](https://www.thelcars.com/license/), which allows free, non-commercial personal use with credit.
