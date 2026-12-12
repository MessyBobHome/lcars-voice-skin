# Changelog

## 1.2.3

- Text sizes is tidier: each part's name says whether it's on the assistant, the screensaver or both, and where, like *Both: Status word (bottom right)*. The long explanation under Part is gone, and Size has a one-line note. Rows you've already saved keep working.

## 1.2.2

- Text sizes now uses steps: Smallest, Smaller, Normal, Larger and Largest. Largest is as big as that part fits on the screen, and Larger is halfway there, so every step makes a difference. Before, many parts looked the same at 150% and 200%, and some of the limits 1.2.1 listed were wrong.
- Open a row and Part says what each part resizes, like *Status word: the big word at the bottom right*. The README lists how big each one gets.
- **Sizes you set before go back to Normal with this update:** set them again under Text sizes.

## 1.2.1

- Text sizes now says what each part sizes and how far it grows, in landscape and portrait. Each part stops at the largest size that fits, so some grow only a little. In landscape the screensaver's clock is already as large as fits; in portrait it grows to 150%.

## 1.2.0

- The screensaver now changes in place with every font, not only one from Home Assistant: settings, alerts and readings update without it reloading.
- Readings and Sidebar readings on the screensaver now update about every 10 seconds, not once a minute.
- Readings can warn: set Warn to Above or Below and a value, and the reading shows in the alert colour past it.
- The 12 text size sliders are now one Text sizes list: add a row for each part to resize, and the rest stay at 100%. This makes room for new settings. **Sizes you set before go back to 100% with this update:** set them again under Text sizes.

## 1.1.2

- Door, window, motion and other binary sensors now show words like Open, Closed, Detected and Clear, in place of on and off, in Readings and Sidebar readings.
- Words in the Readings panel now show in capitals, like the rest of LCARS. Units stay as they are.
- A reading that's unavailable now shows its -- in the alert colour.

## 1.1.1

- A single reading in the Readings panel now shows larger, in the middle of the frame. With two or more, the panel keeps the weather-style layout.
- The Screensaver weather text size is now called Screensaver right panel, since it sizes the Readings panel too.

## 1.1.0

- New Readings choice for the screensaver's right panel: up to six Home Assistant entities, such as a temperature sensor. The first shows large, the rest in a list below it. Its caption can be renamed in Renamed labels.

## 1.0.3

- The screensaver no longer flashes black when a setting or alert changes while a font from Home Assistant is in use. It now changes in place.

## 1.0.2

- Settings changes and alerts now show on the screensaver straight away while a font from Home Assistant is in use. 1.0.1 didn't fix this on the device.

## 1.0.1

- Settings changes now show on the screensaver while a font from Home Assistant is in use. Before, it kept the settings it opened with until it was started again.

## 1.0.0

The first release.

### The voice skin

- An LCARS console after thelcars.com's template, full screen or docked, laid out on a 1280×800 canvas for the Echo Show 8 and scaled to fit other screens.
- An audio monitor that follows the voice, status buttons that light up as the turn moves from listening to processing to responding, and an animated readout.
- What you said sits on one line at the top, beside the banner. In portrait it sits above the answer.
- A long answer scrolls as it's spoken: it waits for the voice to start, then scrolls at about the pace of speech, with fades at the edges where there's more to read. Touch it to stop the scroll and read at your own pace. **Answer scroll speed** under Animation lets it keep up with faster or slower voices.
- A frame drawn around Kiosk Satellite's weather card and picture panels (images, videos, cameras, Wikipedia), so a panel never lands on top of the words, buttons or bars. It follows where Kiosk Satellite puts the panel on any screen size. In portrait the panel takes the top half, so the frame hangs from the top edge with the banner on its bar, and the console moves to the bottom half without the status buttons and the audio monitor.
- **Draw picture frames early**, under Display, draws that frame while the answer is still being written, instead of when the panel arrives. It needs the optional [LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper) integration in Home Assistant. When the helper says no panel is coming, a long answer takes the full width of the screen. Without it, the words keep to the space beside the monitor in case a panel arrives.

### The screensaver

- An LCARS screensaver, independent of the skin, with a sensor monitor or the weather in thelcars.com's image frame.

### Look and settings

- Color eras from thelcars.com, Custom colors, or Follow Home Assistant.
- Text sizes for each part of the console, each stopping where its text can't grow any further on an Echo Show 8.
- A choice of font for the whole console, skin and screensaver: Antonio (the default), Atkinson Hyperlegible, and seven free condensed fonts: Oswald, League Gothic, Barlow Condensed, Saira Condensed, Fjalla One, Roboto Condensed and Big Shoulders Display. Each is sized to fill the console about as Antonio does.
- **Your own fonts from Home Assistant,** through the [LCARS Fonts](https://github.com/MessyBobHome/lcars-fonts) integration: put fonts in its `lcars_fonts` folder and pick one by name in the Font picker, under **From Home Assistant**. They stay private to signed-in users and come over Kiosk Satellite's own connection to Home Assistant, so LCARS makes no network requests of its own. LCARS downloads the picked font once into its storage on the kiosk, sizes it to match, and gets it again only when it changes. Needs Kiosk Satellite 2026.12.1.
- A banner from custom text, the room or the device name, with `{room}`, `{device}`, `{stardate}` and `{time}`. TNG and Continuous stardates, and a 12- or 24-hour clock.
- thelcars.com's animations, with separate speeds for the skin and the screensaver, a slide-up entrance, and a frame rate setting.
- Dimming from the light sensor, sidebar readings from Home Assistant, and renameable labels.

### Alerts

- Yellow, red and blue alerts, set from an Alert select in Home Assistant.

### Performance

- A still console draws nothing. Streaming an answer, the voice level, the scroll and alerts each do only the work they need, so the console stays smooth on an Echo.
