# Changelog

## 1.0.0

The first release.

### The voice skin

- An LCARS console after thelcars.com's template, full screen or docked, laid out on a 1280×800 canvas for the Echo Show 8 and scaled to fit other screens.
- An audio monitor that follows the voice, status buttons that light up as the turn moves from listening to processing to responding, and an animated readout.
- What you said sits on one line at the top, beside the banner. In portrait it sits above the answer.
- A long answer scrolls as it's spoken: it waits for the voice to start, then scrolls at about the pace of speech, with fades at the edges where there's more to read. Touch it to stop the scroll and read at your own pace. **Answer scroll speed** under Animation lets it keep up with faster or slower voices.
- A frame drawn around Kiosk Satellite's weather card and picture panels (images, videos, cameras, Wikipedia), so a panel never lands on top of the words, buttons or bars.
- **Draw picture frames early**, under Display, draws that frame while the answer is still being written, instead of when the panel arrives. It works with the optional [LLM Tool Call Helper](https://github.com/MessyBobHome/llm-tool-call-helper) integration (the default), or by following Home Assistant's conversation log, which needs nothing installed but needs admin access and downloads tens of KB a turn. When it knows no panel is coming, a long answer takes the full width of the screen. When it can't be sure, the words keep to the space beside the monitor.

### The screensaver

- An LCARS screensaver, independent of the skin, with a sensor monitor or the weather in thelcars.com's image frame.

### Look and settings

- Color eras from thelcars.com, Custom colors, or Follow Home Assistant.
- Text sizes for each part of the console, each stopping where its text can't grow any further on an Echo Show 8.
- A choice of answer font, with Antonio as the display face. You can build it with Helvetica Ultra Compressed or another font of your own if you have the rights to it (see the README).
- A banner from custom text, the room or the device name, with `{room}`, `{device}`, `{stardate}` and `{time}`. TNG and Continuous stardates, and a 12- or 24-hour clock.
- thelcars.com's animations, with separate speeds for the skin and the screensaver, a slide-up entrance, and a frame rate setting.
- Dimming from the light sensor, sidebar readings from Home Assistant, and renameable labels.

### Alerts

- Yellow, red and blue alerts, set from an Alert select in Home Assistant.

### Performance

- A still console draws nothing. Streaming an answer, the voice level, the scroll and alerts each do only the work they need, so the console stays smooth on an Echo.
