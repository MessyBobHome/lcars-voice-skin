# LCARS Voice Skin

A voice skin and screensaver for [Kiosk Satellite](https://kiosksatellite.com) that turns your kiosk into a Star Trek computer console.

> **🤖 AI disclosure:** This plugin was developed with substantial help from AI (Anthropic's Claude), which wrote most of the code, documentation and artwork under my direction. Please review it before installing, and report any issues you find.

![LCARS answering a question: lilac, blue, red and orange elbows framing the question and answer, with bracket meters and a readout block](assets/voice-skin.webp)

## Features

- **Voice skin:** when you talk to your assistant, the screen becomes an LCARS console showing what you said and the answer, with meters that follow the voice and status buttons that light up as it listens, thinks and answers. Long answers scroll as they're spoken. Use it full screen, or as a slim bar docked at the bottom.
- **Screensaver:** the same console with a clock, the date and the stardate, plus a sensor sweep, the weather, or readings from your own Home Assistant entities.
- **Alerts:** yellow, red and blue alerts, which Home Assistant automations can turn on.
- **Colors:** palettes from six Star Trek eras, your own colors, or an era chosen by Home Assistant.
- **Picture frames:** Kiosk Satellite's weather, stock, image and video panels get an LCARS frame, and the text moves out of their way.
- **Fonts:** nine free fonts built in, or your own fonts from Home Assistant.

Made for the Echo Show 8 (1280×800) and works on other Kiosk Satellite devices too. Portrait screens work, but the layout is designed for landscape.

| Docked | Portrait |
| --- | --- |
| ![The docked LCARS bar along the bottom of the screen, with what you said and the answer](docs/docked.webp) | ![LCARS on a portrait phone screen, telling a long story](docs/portrait.webp) |

## Requirements

- Kiosk Satellite 2026.12.1 or newer
- Home Assistant, connected to Kiosk Satellite. LCARS reads the room name, the weather and the readings you pick from it.
- Optional: [LCARS Fonts](https://github.com/MessyBobHome/lcars-fonts) in Home Assistant, to use your own fonts. See [Custom fonts](#custom-fonts).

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

[LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper) is a small Home Assistant integration that tells LCARS early whether a picture or weather panel is coming. LCARS then draws the frame sooner, and gives a long answer the full width of the screen when no panel is coming. See [Picture frames](#picture-frames).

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
| Font | Antonio | The font for the whole console. **Antonio** is closest to the show's, and **Atkinson Hyperlegible** is the easiest to read from across a room. The others are Oswald, League Gothic, Barlow Condensed, Saira Condensed, Fjalla One, Roboto Condensed and Big Shoulders Display. Your own fonts are listed under **From Home Assistant**: see [Custom fonts](#custom-fonts). |
| Text sizes | Normal | Add a row for each part to resize, and pick Smallest, Smaller, Normal, Larger or Largest. Smaller and Smallest are three quarters and half size. Largest is as big as that part fits on the screen, and Larger is halfway there. |

The Assistant parts also follow Kiosk Satellite's own **Text size**. Both means the part shows on the assistant and the screensaver.

| Part | What it sizes | Largest |
| --- | --- | --- |
| Assistant: Answer | The reply | 2× (about 1.5× in portrait) |
| Assistant: What you said (top line) | Your words on the top line, and the prompt before you speak | 1.25× |
| Assistant: Tags and actions | The COMPUTER and INPUT tags, and the list of actions taken | Actions 2×. The tags grow only in portrait |
| Assistant: Docked bar | Everything on the docked bar | 2× |
| Both: Banner (top right) | The title at the top right | 1.2× |
| Both: Status word (bottom right) | The big word at the bottom right. On the screensaver, only with Sensor monitor | 1.5× |
| Both: Sidebar labels and top buttons | The labels down the left and the four buttons at the top | 1.5× |
| Both: Readout digits | The block of numbers at the top | 1.2× |
| Both: Meter numbers | The 000 to 070 scales and the caption above them. On the screensaver, only with Sensor monitor | 1.25× |
| Screensaver: Clock | The screensaver's time | About 1.5×, a 12-hour clock about 1.2× |
| Screensaver: Date | The date, and the stardate and room under it | 1.25× |
| Screensaver: Right panel | The weather or Readings panel | 1.2× |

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
| Screensaver animation speed | 100% | The same for the screensaver and its sensor sweep. 0 holds them still, which also saves power. |
| Answer scroll speed | 100% | Raise it if the voice gets ahead of the text, lower it if the text gets ahead of the voice. |
| Entrance | Slide up | Slide up or Fade, for the full screen skin. |
| Frame rate | Auto | Auto starts at full speed and steps down to 30, then 20 fps on a device that can't keep up. Or pick Full, 30 fps or 20 fps. |

### Screensaver

![The screensaver with the weather and forecast on an Echo Show 8, and in portrait on a phone](docs/screensaver.webp)

| Setting | Default | What it does |
| --- | --- | --- |
| Right panel | Sensor monitor | The sensor sweep, the weather, or Readings. |
| Weather entity | | The weather to show, such as `weather.home`. |
| Feels like, Humidity, Wind, Visibility | Humidity on | Extra weather readings. Feels like replaces the temperature. |
| Forecast | On | The next five days. |
| Readings | | Up to six entities, such as a temperature sensor, for the Readings panel. One reading shows large in the middle. With more, the first shows large and the rest in a list below. A label is optional; without one, the entity's name is used. Binary sensors show words like Open or Detected. Set Warn to show a reading in the alert colour when it goes above or below a value. They update about every 10 seconds. |

## Picture frames

Kiosk Satellite shows weather, stock, image and video panels on the right of the screen, or across the top half in portrait. LCARS frames them and keeps the text out of their way. In portrait, the console moves to the bottom half while a panel is up.

| Landscape | Portrait |
| --- | --- |
| ![Kiosk Satellite's weather card in an LCARS frame, beside the answer](docs/picture-frame.webp) | ![In portrait, the weather card in a frame across the top half, with the answer below](docs/picture-frame-portrait.webp) |

LCARS draws the frame when the panel arrives. With the [LLM Tool Call Helper](#optional-llm-tool-call-helper) and **Draw picture frames early** on, it draws the frame while the answer is still coming in. The helper also tells LCARS when no panel is coming, so a long answer can use the whole width of the screen in place of the audio monitor.

![A joke taking the whole width of the screen, with no audio monitor](docs/long-answer.webp)

## Alerts

![LCARS on red alert: the frame pulses red and white and the banner reads RED ALERT](docs/red-alert.webp)

An alert makes the frame pulse and puts the alert's name in the banner, on both the voice skin and the screensaver.

Set it in the plugin's settings, or from Home Assistant: with **ESPHome** turned on in Kiosk Satellite, the plugin's **Alert** select shows up on the kiosk's device page. For example, an automation could switch it to `Red alert` when a smoke detector goes off, and back to `Off` when it clears.

## Stardates

There's no official formula, so there are two styles:

- **TNG (21st century):** five digits like The Next Generation's, moved to this century. Each year starts a new thousand, so 1 January 2026 is `16000.0` and the start of 9 November 2026 is `16854.7`.
- **Continuous:** 1,000 a year counting from 1946, so all of 2026 is in the 80000s.

## Privacy

LCARS makes no network requests of its own. Everything it gets from Home Assistant comes through Kiosk Satellite's connection to it, and nothing it reads is sent anywhere.

- **From Kiosk Satellite:** the voice state, what you said and the answer, and the light sensor for **Dim below**.
- **From Home Assistant:** the kiosk's area (for the room name, through a template), the entities named in its settings, the weather forecast and, with [LCARS Fonts](#custom-fonts), the list of your fonts and the one you pick.
- **Actions it calls:** only `weather.get_forecasts`, which reads the forecast for the weather entity, at most every 30 minutes, and only when the screensaver's Right panel is Weather with Forecast on. It never changes anything in Home Assistant.
- **Stored on the kiosk:** a copy of the font you picked from Home Assistant, and nothing else.
- **Added to Home Assistant:** the **Alert** select, and a **Room light** sensor on kiosks with a light sensor.

It asks Kiosk Satellite for these capabilities:

| Capability | Why |
| --- | --- |
| `voice.skin`, `voice.text` | To be a voice skin and show the conversation. |
| `screensaver` | To be a screensaver. |
| `overlay` | To draw the console. |
| `host.read` | To read the light sensor and Home Assistant entities. |
| `ha` | To look up the kiosk's area with a template, get the weather forecast with `weather.get_forecasts`, and get your fonts from LCARS Fonts. |
| `entities` | To add the Alert select and Room light sensor. |

## Custom fonts

The font in the show is **Helvetica Ultra Compressed**, a paid font that can't be included here. You can use your own copy, or any font you like, by putting it in Home Assistant with the [LCARS Fonts](https://github.com/MessyBobHome/lcars-fonts) integration. Every kiosk can then pick it. Only signed-in Home Assistant users can get the fonts, and LCARS gets them through Kiosk Satellite's own connection.

> **⚠️ Only use a font you have the rights to.** Buy it from a licensed seller, make sure its license allows using it this way, and never share the file.

### Set it up

1. **Install LCARS Fonts** from HACS with the button below, then restart Home Assistant.

   [![Open LCARS Fonts in HACS.](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=MessyBobHome&repository=lcars-fonts&category=integration)

2. **Add it** under **Settings > Devices & services > Add integration > LCARS Fonts**. There's nothing to fill in. It makes a folder called `lcars_fonts` next to `configuration.yaml`.
3. **Copy your fonts into `lcars_fonts`.** On Home Assistant OS, the [Samba share](https://github.com/home-assistant/addons/tree/master/samba) add-on shows the config folder on your network as `config`, and the File editor and Studio Code Server add-ons open it in the browser. On a Container install, it's the folder you mapped to `/config`. Fonts can be `.otf`, `.ttf`, `.woff2` or `.woff`, up to 2 MB each. Each one shows by its file name, so `Helvetica Ultra Compressed.otf` shows as **Helvetica Ultra Compressed**.
4. **Pick one in LCARS.** In the plugin's settings, under **Text**, open the **Font** picker. Your fonts are listed under **From Home Assistant**. If they aren't there yet, press **Refresh** in the picker.

### How it works

- **One download.** LCARS downloads only the font you pick and keeps it on the kiosk, so it keeps working while Home Assistant is away. A 1 MB font takes about five seconds. The copy shows under **Storage** on the plugin's page, and **Clear** there deletes it.
- **Checking for changes.** LCARS looks for new or changed fonts when you open its settings, press **Refresh** in the picker or **Look again** below it, and when it starts with one of your fonts picked. A changed font is downloaded again.
- **Sizing is automatic.** LCARS measures the font against Antonio and sizes it to fill the console about as much, so a narrow font is set larger and a wide one smaller.
- **One font everywhere:** the answer, the labels and the buttons, on the voice skin, the docked bar and the screensaver.
- **Until the font arrives,** the console uses Antonio, and the plugin's page says why.
- **To remove a font,** delete it from `lcars_fonts`. If it's the one in use, LCARS goes back to Antonio.
- **Custom** shows in the picker while there are no fonts in Home Assistant yet, and says what to do. If you pick it, LCARS uses the first font in `lcars_fonts`, by name, once there is one.

### If it doesn't work

**Refresh**, **Look again** and the plugin's page say what went wrong:

| Message | What to do |
| --- | --- |
| LCARS Fonts isn't installed in Home Assistant | Install it from HACS and restart Home Assistant (step 1). |
| LCARS Fonts is installed but not added | Add it under **Settings > Devices & services** (step 2). |
| No fonts in Home Assistant's lcars_fonts folder yet | Check the fonts are in `config/lcars_fonts` and end in `.otf`, `.ttf`, `.woff2` or `.woff`. Files listed as **Left out** aren't fonts LCARS can use, or are over 2 MB: try a fresh copy, or a `.woff2` version, which is much smaller. |
| The picked font is gone from lcars_fonts | It was deleted or renamed. Pick it again under its new name, or pick another. |
| … isn't a font LCARS can use | The file is damaged or isn't really a font. Try a fresh copy. |
| Couldn't reach Home Assistant | Check that Kiosk Satellite is connected to Home Assistant. LCARS keeps using the font it has. |

Any signed-in Home Assistant user can read the fonts, not just administrators, so it works whichever user Kiosk Satellite signs in as.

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
