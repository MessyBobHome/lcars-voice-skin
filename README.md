# LCARS Voice Skin

A voice skin and screensaver for [Kiosk Satellite](https://kiosksatellite.com) that turns your kiosk into a Star Trek computer console.

> **🤖 AI disclosure:** This plugin was developed with substantial help from AI (Anthropic's Claude), which wrote most of the code, documentation and artwork under my direction. Please review it before installing, and report any issues you find.

![LCARS answering a question: lilac, blue, red and orange elbows framing the question and answer, with bracket meters and a readout block](assets/voice-skin.webp)

## Features

- **Voice skin:** when you talk to your assistant, the screen becomes an LCARS console. It shows what you said and the answer, meters that follow the voice, and status buttons that light up as it listens, processes and responds. Long answers scroll along as they're spoken. It works full screen, or as a slim bar docked at the bottom.
- **Screensaver:** the same console with a clock, the date and the stardate, plus a sensor sweep or the weather from Home Assistant.
- **Alerts:** yellow, red and blue alerts, which Home Assistant automations can turn on.
- **Colors:** palettes from six Star Trek eras, your own colors, or an era chosen by Home Assistant.
- **Picture frames:** Kiosk Satellite's weather, image and video panels get an LCARS frame, and the text moves out of their way.

Built for the Echo Show 8 (1280×800), but it works on other Kiosk Satellite devices too. Portrait screens are supported but not optimized: everything works and fits, but the layout was designed for landscape.

| Docked | Portrait |
| --- | --- |
| ![The docked LCARS bar along the bottom of the screen, with what you said and the answer](docs/docked.webp) | ![LCARS on a portrait phone screen, telling a long story](docs/portrait.webp) |

## Requirements

- Kiosk Satellite 2026.10.45 or newer
- Home Assistant, connected to Kiosk Satellite. LCARS reads the room name, the weather and the sidebar readings from it.

## Installation

### Community Plugins (Recommended)

LCARS Voice Skin is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=MessyBobHome/lcars-voice-skin)

Or search for `LCARS Voice Skin` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/MessyBobHome/lcars-voice-skin` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.

### Turn it on

1. In **Settings > Plugin Manager**, switch **LCARS Voice Skin** on.
2. For the voice skin, go to **Voice Satellite > Appearance** and set **Assistant 1 skin** (or **Assistant 2 skin**) to **LCARS Voice Skin**. Set **Theme** to **Dark** so Kiosk Satellite's own panels match.
3. For the screensaver, go to **Screensaver > Screensaver mode** and pick **LCARS console (LCARS Voice Skin)**.

You can use the voice skin, the screensaver, or both.

### Optional: LLM Tool Call Helper

LCARS works fine without this. [LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper) is a small Home Assistant integration that tells LCARS early when a picture or weather panel is coming. With it, LCARS can draw the frame before the panel shows up, and give a long answer the full width of the screen when no panel is coming. See [Picture frames](#picture-frames).

[![Open LLM Tool Call Helper in HACS.](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=MessyBobHome&repository=llm-tool-call-helper&category=integration)

Install it from HACS, restart Home Assistant, then add it under **Settings > Devices & services > Add integration**. There's nothing to set up in the helper or in LCARS.

## Settings

All settings are in **Settings > Plugin Manager > LCARS Voice Skin**, and changes show right away.

### Alert

| Setting | Default | What it does |
| --- | --- | --- |
| Alert | Off | Puts the console on Yellow, Red or Blue alert. See [Alerts](#alerts). |

### Colors

![The console in each color era: Classic, Nemesis Blue, Lower Decks, Lower Decks PADD, Picard and Voyager](docs/color-eras.webp)

| Setting | Default | What it does |
| --- | --- | --- |
| Color era | Classic | A palette from [thelcars.com's color guide](https://www.thelcars.com/colors.php): Classic, Nemesis Blue, Lower Decks, Lower Decks PADD, Picard or Voyager. **Custom** lets you pick each color. **Follow Home Assistant** reads the era from an entity. |
| Era entity | | For Follow Home Assistant. An entity whose state is an era's name, such as an `input_select`. |
| Frame, Second frame, Accent, Highlight, Alert, Answer text, Brackets, Scale numbers, Bright | Classic's colors | For Custom. Each one says where its color is used. |

### Text

| Setting | Default | What it does |
| --- | --- | --- |
| Font | LCARS | The font for the whole console, on the voice skin and the screensaver. **LCARS** is Antonio unless you [build it with your own](#using-the-official-font-or-your-own). **Antonio** always uses Antonio. **Atkinson Hyperlegible** is the easiest to read from across a room. Or pick one of seven other free condensed fonts: Oswald, League Gothic, Barlow Condensed, Saira Condensed, Fjalla One, Roboto Condensed or Big Shoulders Display. |
| Text sizes | 100% | A slider for each part: Answer, What you said, Tags and actions, Banner, Status word, Sidebar and buttons, Readout digits, Meter numbers, Docked bar, and the screensaver's clock, date and weather. Each one goes up to the largest size that fits on an Echo Show 8. |

Answer, What you said, Tags and actions and Docked bar also follow Kiosk Satellite's own **Text size**.

### Display

| Setting | Default | What it does |
| --- | --- | --- |
| Banner shows | Custom text | The big title at the top right: your own text, the room or the device name. |
| Banner text | LCARS ACCESS 47 | Can include `{room}`, `{device}`, `{stardate}` and `{time}`. Leave empty for no banner. |
| Room name | | Leave empty to use the kiosk's area in Home Assistant. |
| Kiosk entity | | Optional. Any entity on this kiosk, to help find its area if the device was renamed. |
| Computer name | Computer | The tag above the answer. |
| Stardate style | TNG (21st century) | TNG or Continuous. See [Stardates](#stardates). |
| Clock format | 24-hour | 24-hour, 12-hour, or 12-hour without AM/PM. |
| Sidebar readings | | Shows Home Assistant values, or your own text, in the sidebar blocks, like *WARP CORE 3.2 kW*. |
| Dim below | 8 lx | Dims the console when the kiosk's light sensor reads darker than this. 0 turns it off. |
| Draw picture frames early | On | Uses the [optional helper](#optional-llm-tool-call-helper). See [Picture frames](#picture-frames). |
| Helper's sensor | `sensor.llm_tool_call` | The helper's sensor. Change it only if you renamed it in Home Assistant. |

### Labels

| Setting | Default | What it does |
| --- | --- | --- |
| Renamed labels | | Change the text of any label, such as the status buttons, monitor captions or alert banners. |

### Animation

| Setting | Default | What it does |
| --- | --- | --- |
| Assistant animation speed | 100% | Speed of the voice skin's readout, top sidebar block and blinking button. 0 stops them. The meters still move. |
| Screensaver animation speed | 100% | The same for the screensaver, and its sensor sweep. 0 holds them still, which also saves power. |
| Answer scroll speed | 100% | Raise it if the voice gets ahead of the text, lower it if the text gets ahead of the voice. |
| Entrance | Slide up | Slide up or Fade, for the full screen skin. |
| Frame rate | Auto | Auto starts at full speed and steps down to 30, then 20 fps on a device that can't keep up. Or pick Full, 30 fps or 20 fps. |

### Screensaver

![The screensaver with the weather and forecast on an Echo Show 8, and in portrait on a phone](docs/screensaver.webp)

| Setting | Default | What it does |
| --- | --- | --- |
| Right panel | Sensor monitor | The sensor sweep, or the weather. |
| Weather entity | | The weather to show, such as `weather.home`. |
| Feels like, Humidity, Wind, Visibility | Humidity on | Extra weather readings. Feels like replaces the temperature. |
| Forecast | On | The next five days. |

## Picture frames

Kiosk Satellite shows weather, stock, image and video panels on the right side of the screen, or across the top half in portrait. LCARS draws an LCARS frame around them and keeps the text out of their way, on any screen size. In portrait, the console moves to the bottom half while a panel is up, without the status buttons and the audio monitor.

| Landscape | Portrait |
| --- | --- |
| ![Kiosk Satellite's weather card in an LCARS frame, beside the answer](docs/picture-frame.webp) | ![In portrait, the weather card in a frame across the top half, with the answer below](docs/picture-frame-portrait.webp) |

On its own, LCARS draws the frame when the panel arrives. With the [optional LLM Tool Call Helper](#optional-llm-tool-call-helper) installed, **Draw picture frames early** (on by default) draws it sooner, while the answer is still coming in. The helper also tells LCARS when no panel is coming, so a long answer gets the whole width of the screen in place of the audio monitor. Without the helper, the setting does nothing, and LCARS keeps the answer beside the monitor in case a panel arrives.

![A joke taking the whole width of the screen, with no audio monitor](docs/long-answer.webp)

## Alerts

![LCARS on red alert: the frame pulses red and white and the banner reads RED ALERT](docs/red-alert.webp)

An alert makes the frame pulse and puts the alert's name in the banner, on both the voice skin and the screensaver.

You can set it in the plugin settings, or from Home Assistant: with **ESPHome** turned on in Kiosk Satellite, the plugin's **Alert** select shows up on the kiosk's device page. For example, an automation could switch it to `Red alert` when a smoke detector goes off, and back to `Off` when it clears.

## Stardates

There's no official formula, so there are two styles:

- **TNG (21st century):** five digits like The Next Generation's, moved back to this century. Each year starts a new thousand, so 1 January 2026 is `16000.0` and the start of 9 November 2026 is `16854.7`.
- **Continuous:** 1,000 a year counting from 1946, so all of 2026 is in the 80000s.

## Privacy

LCARS makes no network requests of its own. From Kiosk Satellite it reads the voice state, what you said and the answer, and the light sensor for **Dim below**. From Home Assistant it reads the kiosk's area (for the room name), the entities named in its settings (including the helper's sensor while **Draw picture frames early** is on) and the forecast for the weather entity. Nothing it reads is stored or sent anywhere. It adds two entities to the kiosk: the **Alert** select, and a **Room light** sensor on kiosks with a light sensor.

It asks Kiosk Satellite for these capabilities:

| Capability | Why |
| --- | --- |
| `voice.skin`, `voice.text` | To be a voice skin and show the conversation. |
| `screensaver` | To be a screensaver. |
| `overlay` | To draw the console. |
| `host.read` | To read the light sensor and Home Assistant entities. |
| `ha` | To look up the kiosk's area for the room name, and to get the weather forecast. |
| `entities` | To add the Alert select and Room light sensor. |

## Using the official font, or your own

LCARS comes with [Antonio](https://github.com/googlefonts/antonioFont), a free font close to the one in the show. The real one is **Helvetica Ultra Compressed**, a paid font that can't be included here. You can build LCARS with your own copy, or with any other font you like.

> **⚠️ Only use a font you have the rights to.** Buy it from a licensed seller and make sure its license allows embedding it in an app. Never share the font file, or a build that contains it.

1. Clone this repository.
2. Save your font as `assets/hud/fonts/lcars.otf` (or `.ttf` or `.woff2`).
3. Build it (see [Building](#building)).
4. In Kiosk Satellite, uninstall the Community Plugins version if you have it, then install the ZIP from `dist/` with **Settings > Plugin Manager > Developer Tools > Install from ZIP**. It installs switched off, so switch it on.

A ZIP install doesn't get updates from Community Plugins, so build it again from each new release. The `.gitignore` keeps your font out of the repository.

## Building

You'll need Python 3, JDK 17 or newer, and the Android SDK, with `ANDROID_HOME` and `JAVA_HOME` set.

```sh
python3 tools/test.py
python3 tools/build.py
```

The ZIP is saved in `dist/`. To preview the console in a browser, open `assets/hud/index.html?demo`.

Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## Credits

**LCARS** was created by Michael Okuda, the graphic designer behind Star Trek's computer screens, starting with Star Trek: The Next Generation. This console is a tribute to his work.

**Design:** LCARS Inspired Website Template designed & developed by Jim Robertus, [www.TheLCARS.com](https://www.thelcars.com), with modifications. The layout, colors, image frame, animations and alert pulse are adapted from his template for Kiosk Satellite.

**Code:** built on the structure of [Bladerunner visualiser](https://github.com/MozKaboom/bladerunner-voice-skin) by MozKaboom. The `sdk/` and `tools/` folders come from the [Kiosk Satellite plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins).

**Fonts:** [Antonio](https://github.com/googlefonts/antonioFont), [Atkinson Hyperlegible](https://www.brailleinstitute.org/freefont/) (Braille Institute of America), [Oswald](https://github.com/googlefonts/OswaldFont), [League Gothic](https://github.com/theleagueof/league-gothic), [Barlow Condensed](https://github.com/jpt/barlow), [Saira Condensed](https://github.com/Omnibus-Type/Saira), [Fjalla One](https://github.com/SorkinType/FjallaOne), [Roboto Condensed](https://github.com/googlefonts/roboto-classic) and [Big Shoulders Display](https://github.com/xotypeco/big_shoulders), all under the SIL Open Font License, from [Fontsource](https://fontsource.org). Their licenses are in `assets/hud/fonts`.

**Trademarks:** STAR TREK and related marks are trademarks of CBS Studios Inc. This is a fan project, not affiliated with or endorsed by CBS Studios Inc., Paramount or TheLCARS.com.

## License

- **Code:** [Apache-2.0](LICENSE).
- **LCARS design:** the parts adapted from TheLCARS.com stay under [TheLCARS.com's license](https://www.thelcars.com/license/), which allows free, non-commercial personal use with credit.
