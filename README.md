# LCARS

A [Kiosk Satellite](https://kiosksatellite.com) voice skin and screensaver styled after a starship computer console. When you talk to the assistant, the screen becomes an LCARS panel: elbows and bars frame what you said and the answer in tall condensed type, a block of readout digits ticks over, two bracket meters follow the voice, and the status buttons light up as the computer listens, processes and responds. While the kiosk is idle, the same console can show the time, the stardate and a sensor sweep or the weather.

> **🤖 AI disclosure:** This plugin was developed with substantial help from AI (Anthropic's Claude), which wrote most of the code, documentation and artwork under my direction. Please review it before installing, and report any issues you find.

![LCARS answering a question: lilac, blue, red and orange elbows framing the question and answer, with bracket meters and a readout block](assets/voice-skin.webp)

Built for the Echo Show 8 (1280×800), but it works on other Kiosk Satellite devices too: the console scales to fit any screen, landscape or portrait. The text size sliders are tuned to the Echo Show 8's screen, so on other sizes their limits may land a little differently.

## Installation

### Community Plugins (Recommended)

LCARS is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=MessyBobHome/lcars-voice-skin)

Or search for `LCARS` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/MessyBobHome/lcars-voice-skin` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.

New plugins start switched off, so turn **LCARS** on afterwards. To try a local build instead, use **Plugin Manager > Developer Tools > Install from ZIP** with the ZIP from `dist/`. See [Build](#build).

### Optional: LLM Tool Call Helper

LCARS works fully without it. [LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper) is a small Home Assistant integration, made alongside this plugin, that tells LCARS when Kiosk Satellite is about to show a picture or weather card. With it, LCARS draws the frame before the picture lands and gives a long answer the whole screen when no picture is coming. Without it, the frame comes with the picture and the words keep to the left. See [Draw picture frames early](#the-voice-skin).

[![Open your Home Assistant instance and open LLM Tool Call Helper in the Home Assistant Community Store.](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=MessyBobHome&repository=llm-tool-call-helper&category=integration)

Install it from HACS with the button (or search for **LLM Tool Call Helper** in HACS), restart Home Assistant, then add it under **Settings > Devices & services > Add integration**. There's nothing to set up, and nothing to change in LCARS.

## Use it

LCARS is two things. Use either or both; picking one doesn't pick the other.

- **Voice skin:** in **Voice Satellite > Appearance**, pick **LCARS** for **Assistant 1 skin**, **Assistant 2 skin** or both. Press **Preview** or say the wake word.
- **Screensaver:** in **Screensaver > Screensaver mode** (or a schedule entry), pick **LCARS console (LCARS)**.

### The voice skin

It has a look for each **Overlay mode**:

- **Full screen:** the full LCARS panel. The words sit on the left and the audio monitor on the right; in portrait the monitor moves under the words. On a landscape screen the words always keep to the left of the space Kiosk Satellite's pictures land in, with the monitor beside them. What you said sits on one line up top, beside the banner, cut short with … when it's longer; in portrait it sits above the answer. The answer keeps its size, and a long one scrolls as it's spoken, the way Kiosk Satellite's Lens Flares skin does: it holds at the top until the voice starts, then eases to a reading pace that reaches the end with the voice, fading at an edge with more to read. A finger stops it, so you can scroll back and read at your own pace. It slides up from the bottom when a turn starts and back down when it ends (or fades, with **Entrance**). The console stays loaded between turns, out of sight, so each turn slides in a console that's already drawn, never at the wrong size or color first.
- **Docked:** a slim LCARS bar at the bottom: an end cap showing the state, the latest words between two rails, and a small level meter. The dashboard stays in view and usable.

Each turn plays out like this:

- **Listening:** the Listening button blinks, the panel shows *Awaiting vocal input* and the meters follow your voice.
- **Processing:** the sidebar blocks and bars chase, the readout races and a scan sweeps down the monitor.
- **Responding:** the answer appears as it arrives, with a cursor while it streams. With **Show tool use** on, the last three actions appear under it.
- **Standing by:** the words stay until the turn closes.

**The audio monitor** follows the voice level Kiosk Satellite reports about 30 times a second: yours while it listens, the assistant's while it answers. The left bracket is a VU meter for the voice now, the right one holds the recent peak, and the bars between ripple outward from the middle, each pair a moment older.

The skin follows these **Voice Satellite > Appearance** settings:

| Setting | What it does |
| --- | --- |
| Background | How dark the full screen backdrop is. Skin default is 94%. |
| Text size | Scales the words in both looks. The docked bar grows taller to fit. |
| Reactive activity bar | Off, the meters stop following the voice. |
| Theme | LCARS is always dark. Set it to **Dark** so Kiosk Satellite's own panels (below) read well on it. |

**Kiosk Satellite's panels.** Kiosk Satellite draws its weather, stock quote, image and video panels over the skin at the right of a landscape screen, without telling skins when. LCARS guesses from the turn's actions (such as *Get weather forecast*, or anything with image, video, camera or photo in it), as Hovi does. A Wikipedia or web search brings a picture only sometimes (none for an article without one, or a failed search), so its name alone draws no frame; the words just keep to the safe zone. Those arrive about when the panel does, so the frame is drawn ahead, out of sight, and the plugin hands the page each new action on its own, ahead of the words, so it comes up as soon as the kiosk can draw it. The words always keep out of the space a picture lands in, so a panel never covers them, even for the moment before the frame is up. The console then makes way: the buttons and audio monitor step aside, the bars and words end short of the panel, and thelcars.com's image frame is drawn round the space the panel lands in, with the status as its title: a narrower one for weather and quotes, and for anything with a picture (images, videos, cameras, a Wikipedia article's picture), whose size varies, the largest space Kiosk Satellite gives one, the frame running off the right edge of the screen. Timers and errors work as usual.

**Draw picture frames early** gets the frame up before the panel. Kiosk Satellite reads Home Assistant's conversation log once the answer is finished, and only then shows its panel, but Home Assistant adds each tool's result to that log seconds earlier, as soon as the tool returns. LCARS can hear of it then, two ways:

- **[LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper)** (the default, optional to install): a small Home Assistant integration made alongside this plugin and installed through HACS (see [Optional: LLM Tool Call Helper](#optional-llm-tool-call-helper)), with one entity, `sensor.llm_tool_call`. It changes as each tool returns: its state names the tool's LLM API (such as *Voice Satellite: Image Search*), with whether the result has something to show, the words that started the turn and the time. LCARS follows that one entity and takes a change when the words are the ones it just heard and the time is new and within 30 seconds, then draws the card for the weather or a quote, or the wide frame for anything else with something to show. A Wikipedia article or web search without a picture gets no frame. Without the helper installed, it works as **Off**, and the plugin's page mentions the helper as an option.
- **Conversation log**: LCARS follows Home Assistant's conversation log itself, matching the conversation to this kiosk by its words. Nothing to install, but it needs the admin access Kiosk Satellite uses to show actions, and it downloads the whole log, tens of KB a turn.

With either, what it hears decides: a result with something to show draws its frame, and one with nothing to show (a failed search, an article without a picture) draws none, whatever the action is called. A turn with no panel coming also frees the screen: an answer too long for its space beside the audio monitor takes the whole width, the monitor and the status word stepping aside for the rest of the turn, while a short one leaves them be. The tool's result always arrives before the AI writes its answer, so the words start out in the right place. Without a working source, or a turn it can't be sure of, the words keep to the safe zone as described above.

**Double tap** anywhere dismisses the turn, as with Kiosk Satellite's own skins, except on a reply long enough to scroll, where touches scroll it instead.

### The screensaver

The same console, with a large clock, the date, the stardate and the room where the conversation goes. It follows the same colors, text sizes, labels, banner and alerts. Kiosk Satellite still decides when it starts and what wakes the screen, and keeps its widgets, At a Glance and pixel shift.

**Screensaver > Right panel** picks what shows on the right:

- **Sensor monitor** (the default): the bracket meters with a slow sensor sweep.
- **Weather:** a Home Assistant weather entity in thelcars.com's [image frame](https://www.thelcars.com/image-frame.php): an icon and the temperature, the conditions, a reading for each toggle that's on (**Feels like**, **Humidity**, **Wind**, **Visibility**) and, with **Forecast**, the next five days. Weather entities no longer carry a forecast, so LCARS asks Home Assistant's `weather.get_forecasts` for it, at most every 30 minutes; without a daily forecast the panel shows today alone.

Kiosk Satellite rebuilds a screensaver for every change, so sensor readings and the weather update it at most once a minute. Settings and alerts apply at once.

## Alerts

**Alert** puts the console on **Yellow alert**, **Red alert** or **Blue alert** (Voyager's landing alert), after thelcars.com's [Red Alert theme](https://www.thelcars.com/themes/red-alert.html): the frame pulses between white and the alert's color, each part a moment after the last so the pulse sweeps across, the readout flickers and the banner names the alert. Red pulses every second, blue every 1.5 and yellow every 2. Alerts show on the skin and the screensaver, and pulse even with animation off.

Set it in the plugin settings, or from Home Assistant: LCARS adds an **Alert** select to the kiosk, which reaches Home Assistant through Kiosk Satellite's ESPHome connection like its other entities.

- Turn on **ESPHome** in Kiosk Satellite and add the kiosk to Home Assistant's ESPHome integration.
- The select is **LCARS Alert** on the kiosk's device page (object ID `plugin_lcars_voice_skin____select_alert`). It also shows in **Plugin Manager > LCARS > Readings**.
- A choice from either side is saved as the **Alert** setting, so it holds across restarts.

For example, an automation can call `select.select_option` with `Red alert` when a smoke detector trips and `Off` when it clears.

Upgrading from a version before 1.11, which had a **Red alert** switch: delete the old switch under the kiosk's device in Home Assistant.

## Settings

**Settings > Plugin Manager > LCARS**. Changes show at once while the skin is on screen, or on the next turn.

### Colors

**Color era** picks a palette from [thelcars.com's color guide](https://www.thelcars.com/colors.php), each color given the same role, so the console reads the same in any era:

| Era | Frame, second frame, accent, highlight, alert, answer text |
| --- | --- |
| Classic | bluey `#8899ff`, almond `#d29b7f`, orange `#eb943a`, african-violet `#baa4e5`, red `#cf4f4f`, almond-creme `#fcc19f` |
| Nemesis Blue | cool `#6699ff`, evening `#2266ff`, tangerine `#ff8833`, ghost `#88bbff`, cardinal `#da2537`, moonbeam `#ebf0ff` |
| Lower Decks | orange `#ff7700`, honey `#ffcc99`, daybreak `#ff9911`, harvestgold `#ffaa44`, october-sunset `#ff4400`, butter `#ffeecc` |
| Lower Decks PADD | alpha-blue `#5588ee`, arctic-snow `#99ccff`, radioactive `#88eeff`, beta-blue `#7799dd`, sunset-red `#ff3500`, starship-white `#f3f3fc` |
| Picard | blue `#37a6d1`, light-gray `#9ea5ba`, light-orange-red `#ff6753`, bright-blue `#41c4f7`, orange-red `#e7442a`, starlight `#f3f4f7` |
| Voyager | andorian-blue `#55a7ff`, flat-dark-earth `#cc9966`, autumn-leaves `#fb9004`, command-gold `#ffbb33`, red-alert `#ff3300`, pumpkin-seed `#ffe1ca` |

- **Custom** shows a color picker for each role: Frame, Second frame, Accent, Highlight, Alert, Answer text, Brackets, Scale numbers and Bright. Each setting says where its color shows.
- **Follow Home Assistant** takes the era from an **Era entity** whose state is an era's name, such as an `input_select` with the options above (and Custom), so an automation can change the look. Case and spacing don't matter (`lower-decks` works); anything else shows Classic.

### Text

**Answer font** sets the answer's font, full screen and docked: **LCARS** (the console's own), **Antonio** (a little wider) or **Atkinson Hyperlegible** (the Braille Institute's face, easiest to read across a room).

Each size slider starts at 50% and goes as high as that text can grow on an Echo Show 8 before it would run into its neighbors, so every step changes something. A setting only ever shrinks its own text, never another's. **Answer**, **What you said**, **Tags and actions** and **Docked bar** apply on top of Kiosk Satellite's own **Text size**; the rest are fixed parts of the frame.

| Slider | Up to | What it sizes |
| --- | --- | --- |
| Answer | 200% | The answer. |
| What you said | 125% | Your words, on one line up top, and the prompt before you speak. |
| Tags and actions | 200% | The Computer tag and the actions list. The Input tag up top stays at most its usual size. |
| Banner | 120% | The large title at the top right. A long title shrinks to fit. |
| Status word | 150% | Listening, Processing and the rest, at the bottom right. |
| Sidebar and buttons | 150% | The sidebar labels and the four status buttons. |
| Readout digits | 120% | The block of flickering numbers. Columns that no longer fit are hidden, not cut. |
| Meter numbers | 125% | The 000 to 070 scales and the monitor's caption. |
| Docked bar | 200% | Everything on the docked bar. The bar grows to fit. |
| Screensaver clock | 150% | The screensaver's time. |
| Screensaver date | 125% | The date, stardate and room under the time. A long line shrinks to fit. |
| Screensaver weather | 120% | The weather panel. When it runs out of room, as past 100% or with every reading on, the readings and forecast give up room first, so the temperature stays large. |

### Display

| Setting | What it does |
| --- | --- |
| Banner shows | **Custom text** (the default), **Room** (the kiosk's area in Home Assistant) or **Device name** (its name in Kiosk Satellite). |
| Banner text | With Custom text. `{room}`, `{device}`, `{stardate}` and `{time}` fill in by themselves, as in `LCARS / {room} • {stardate}`. Empty for no banner. |
| Room name | Empty uses the kiosk's area from Home Assistant; type a name to use instead. Also shown under the screensaver's time. |
| Kiosk entity | Optional. Any entity on this kiosk, to find its area when the device name doesn't, such as after renaming the device in Home Assistant. |
| Computer name | The tag over the answer, **Computer** unless changed. Also on the docked bar's end cap if it's short. |
| Stardate style | **TNG (21st century)** (the default) or **Continuous**. See [Stardates](#stardates). |
| Clock format | **24-hour** (the default), **12-hour** or **12-hour, no AM/PM**, for the sidebar clock, `{time}` and the screensaver. |
| Sidebar readings | Each row puts a Home Assistant reading, or your own text, in one of the sidebar's seven blocks (1 Top, 2 Clock, 3 Stardate, 4 Code, 5 Status, 6 Voice level, 7 Bottom): a **Label** such as `WARP CORE`, then the **Entity**'s value and unit, as in *WARP CORE 3.2 kW*. Blocks without a row keep their LCARS code, the time, the stardate, the status or the voice level. |
| Draw picture frames early | **LLM Tool Call Helper** (the default; uses the optional [integration](https://github.com/MessyBobHome/llm-tool-call-helper) when it's installed, and works as **Off** when it isn't), **Conversation log** or **Off**: where LCARS hears that a tool has returned, so the frame for a picture or weather panel goes up before the answer is done. See **Kiosk Satellite's panels** under [Use it](#use-it). |
| Tool call entity | LLM Tool Call Helper's entity, `sensor.llm_tool_call` unless you renamed it. |
| Dim below | Dims the skin and screensaver while the kiosk's light sensor reads below this many lux (8 by default), until the room is half as bright again (at least 3 lx more), so it doesn't flicker at the edge. **0 turns it off.** **Room light** under **Plugin Manager > LCARS > Readings**, also an illuminance sensor in Home Assistant, shows what the sensor sees. Devices without a light sensor stay at full brightness. |

The room is the **Area** the kiosk's device is in under **Settings > Devices & services** in Home Assistant. LCARS asks only when the banner shows the room, with a template that returns just the area's name, and falls back to the device name when there is none.

### Labels

**Renamed labels** renames any label: add a row, pick the label and type its text. The rest keep their defaults.

| Label | Default | Where it shows |
| --- | --- | --- |
| Listening, Processing, Responding, Standing by | as named | The status buttons, status word, sidebar and docked end cap. Long ones shrink to fit the buttons. |
| Awaiting prompt | Awaiting vocal input | Before you speak |
| Input tag | Input | The tag over what you said (the tag over the answer is **Computer name**) |
| Yellow, Red and Blue alert banner | Yellow alert, Red alert, Blue alert | The banner during that alert |
| Monitor: listening, processing, responding, standing by | Vocal input monitor, Computer core access, Audio output monitor, Subspace monitor idle | The audio monitor's caption |
| Weather caption | *(entity name)* conditions | The screensaver's weather panel |

### Animation

| Setting | What it does |
| --- | --- |
| Assistant animation speed | The skin's decorative motion, timed as on thelcars.com at 100%: the readout rows appear top down every 6 seconds and flash white twice, the top sidebar block swaps colors every 2.75 seconds and the lit button blinks. 200% is twice as fast; **0 turns it off**. The meters, the Processing chase and alerts still move, since they show what's happening. |
| Screensaver animation speed | The same for the screensaver, with its sensor sweep. 0 holds it still and saves power. |
| Answer scroll speed | How fast a long answer scrolls as it's spoken, from 50% to 200%. 100% (the default) paces for a voice of about 170 words a minute. If the voice runs ahead of the words, raise it; if the words run ahead of the voice, lower it. |
| Entrance | **Slide up** (the default) or **Fade**, for the full screen skin. The docked bar always slides. |
| Frame rate | **Auto** (the default) starts at full speed and steps down to 30, then 20 fps on a device that can't keep up. **Full**, **30 fps** and **20 fps** fix it. |

### Screensaver

**Right panel** (Sensor monitor or Weather), **Weather entity** and the weather toggles: see [The screensaver](#the-screensaver).

## Stardates

The sidebar shows a stardate, and `{stardate}` puts one in the banner. There is no official formula, so there are two styles:

- **TNG (21st century):** read like The Next Generation's `41986.0`, where 4 is the 24th century, 1 the season and the rest 1,000 units through the year. Counting back, the 21st century is 1 and the year's last digit stands in for the season, so 9 November 2026 is `16856.8`. Like the season digit, the year digit starts again each decade (2030 is `10000.0`).
- **Continuous:** 1,000 a year from 1946, so 2026 runs `80000.0` to `80999.9` and no year repeats.

Both round down to a tenth, so the last moments of a year never read as the next one.

## Privacy

LCARS makes no network requests of its own, and its page refuses anything that isn't one of the plugin's own files. It reads the voice state, level and conversation text from Kiosk Satellite, and the light level when **Dim below** is on. Through Kiosk Satellite's Home Assistant connection it reads only what the settings name: the kiosk's area (when the banner shows the room), the era entity, the weather entity and its forecast, and the sidebar readings' entities. For **Draw picture frames early** it follows LLM Tool Call Helper's entity, or with **Conversation log**, Home Assistant's list of conversations and, for this kiosk's turn, that conversation's log (your words, the tools called and their results), only to choose the frame; nothing from either is kept. It publishes the **Alert** select and the **Room light** sensor. Nothing is stored or sent anywhere else.

It asks Kiosk Satellite for these capabilities: `voice.skin` and `voice.text`, to be a voice skin and read the turn; `screensaver`, to be a screensaver; `overlay`, to draw the console; `host.read`, to read the light level and the Home Assistant entities above; `ha`, to read the kiosk's area, ask the weather entity for its forecast (a read-only request that changes nothing) and, with **Conversation log**, follow the conversation log; and `entities`, to publish its own two.

## How it works

The plugin follows only the skin choice until LCARS is picked for an assistant, then the turn's events, and lets them go when another skin is picked, so it costs nothing while unused. Home Assistant entities are each followed once, however many settings name them.

The skin's overlay is built when LCARS is picked and kept, out of sight, between turns; the plugin slides or fades the view in once the page has drawn the turn, and out again after it. Its updates to the page are coalesced, one at a time, so a busy page never falls behind on old ones.

The skin's overlay takes no touches, so Kiosk Satellite's double tap keeps working. While the reply has more than fits, the page tells the plugin where it is, and the plugin lays a small clear touch area over just the reply that hands its touches to the page, so it scrolls and flings as usual.

The console is a web page in `assets/hud`, shown in the overlay and as the screensaver:

| File | What's in it |
| --- | --- |
| `index.html` | The markup. |
| `lcars.css` | The layout, on a 1280×800 canvas scaled to the screen, and the animations. |
| `lcars.js` | Fitting, colors, the clock, the meters and `lcars.update(state)` / `lcars.level(value)`, which the plugin calls as the turn changes. |
| `demo.js` | A made-up turn for trying the page in a browser. Only loaded with `?demo`. |

To try it on a computer, open `assets/hud/index.html` with:

- `?demo` for the full screen skin playing a question and answer, or `?demo=weather` for a weather turn
- `?mode=docked&demo` for the docked bar
- `&phase=listening`, `thinking`, `answering` or `done` to hold one step
- `?mode=screensaver` for the screensaver
- any setting, such as `&era=Picard&textAnswer=150&alert=Red alert`

To change the layout, edit the frame sizes on `.stage` in `lcars.css` (sidebar width, bar height, elbow curves, bar positions), in pixels on the 1280×800 canvas.

## Using the official font, or your own

LCARS ships with [Antonio](https://github.com/googlefonts/antonioFont), a free condensed face that's close to the shows' look. The type on screen in Star Trek is **Helvetica Ultra Compressed** (Swiss 911 Ultra Compressed is the usual equivalent). Those are commercial fonts, so they can't be included here, but you can build LCARS with your own copy.

> **⚠️ Only do this with a font you have the rights to use.** Buy it from a licensed seller, and check that its license allows embedding the font in an app; some desktop-only licenses don't. Never publish the font file or share a ZIP that contains it.

Any other font works the same way, so you can give the console a custom face too.

1. **Get the font file**, as `.otf`, `.ttf` or `.woff2`.
2. **Add it to the plugin.** Clone this repository and save the file as `assets/hud/fonts/lcars.otf` (or `lcars.ttf` or `lcars.woff2`). The console uses it everywhere instead of Antonio, with type set 20% larger to suit an ultra-condensed face. With **Answer font** on **LCARS**, the answer uses it too.
3. **Build it,** as described in [Build](#build). The ZIP in `dist/` contains your font.
4. **Install it** with **Settings > Plugin Manager > Developer Tools > Install from ZIP** in Kiosk Satellite. It has the same plugin ID, so it replaces a copy installed from Community Plugins.

Updating from Community Plugins installs the public build, which goes back to Antonio, so rebuild with your font after each update. `.gitignore` keeps `lcars.*` out of the repository, so the font can't be committed by accident.

## Build

Needs Python 3, JDK 17 or newer and an Android SDK with a platform and build-tools (set `ANDROID_HOME` and `JAVA_HOME` as needed).

```sh
python3 tools/test.py
python3 tools/build.py
```

The ZIP is `dist/lcars-voice-skin-<version>.zip`. Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## Credits

**LCARS.** The LCARS (Library Computer Access/Retrieval System) interface was created by Michael Okuda, the scenic art supervisor and graphic designer for Star Trek, whose screens first appeared in Star Trek: The Next Generation. This console is a tribute to his work.

**Design.** LCARS Inspired Website Template designed & developed by Jim Robertus, [www.TheLCARS.com](https://www.thelcars.com), **with modifications**: adapted from a web page into a Kiosk Satellite voice skin and screensaver; the Classic theme's frame (its 5 px seams, 22 px bars, elbow curves and pill buttons) redrawn on a 1280×800 canvas around a conversation, a clock and an audio monitor; the eras from the [color guide](https://www.thelcars.com/colors.php) given roles in the console; the [image frame](https://www.thelcars.com/image-frame.php) drawn round the weather; the data cascade, top panel and button animations and the [Red Alert theme](https://www.thelcars.com/themes/red-alert.html)'s pulse reimplemented with speed settings.

**Code.** Built on the structure of [Bladerunner visualiser](https://github.com/MozKaboom/bladerunner-voice-skin) by MozKaboom. The SDK interfaces in `sdk/` and the build tools in `tools/` come from the [Kiosk Satellite plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins).

**Fonts.** [Antonio](https://github.com/googlefonts/antonioFont) and [Atkinson Hyperlegible](https://www.brailleinstitute.org/freefont/) (Braille Institute of America) are included under the SIL Open Font License; the licence texts are in `assets/hud/fonts`. A display face such as Helvetica Ultra Compressed can be added to your own build (see [Using the official font, or your own](#using-the-official-font-or-your-own)) and is never part of this repository.

**Trademarks.** STAR TREK and related marks are trademarks of CBS Studios Inc. This project is fan art, not affiliated with or endorsed by CBS Studios Inc., Paramount or TheLCARS.com.

**Use.** The design falls under [TheLCARS.com's license](https://www.thelcars.com/license/), which allows free, non-commercial personal use with credit, as above, and does not allow the template, modified or not, to be sold, distributed or used commercially without the author's written consent. Keep this plugin to your own kiosks unless you have that consent.

## License

Two licenses apply, because two kinds of work are in here:

- **Code:** the Java plugin, the tests, the page's scripts and the build files are [Apache-2.0](LICENSE). The SDK interfaces in `sdk/` and the build tools in `tools/` come from the [Kiosk Satellite plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins) under the same license.
- **Design:** the LCARS look taken from TheLCARS.com (the layout, dimensions, animation timings and color palettes in `assets/hud`) stays under [TheLCARS.com's license](https://www.thelcars.com/license/), whatever this repository's license says. See **Use** under Credits.
