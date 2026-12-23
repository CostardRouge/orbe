<p align="center">
  <img src="../docs/orbe/banner.jpg" alt="Orbe, a calm home screen for Google TV: apps as spheres on a mint gradient, with the time, the date and the air of the house on one line." width="900">
</p>

<p align="center">
  <b>English</b> · <a href="README.fr.md">Français</a>
</p>

<p align="center">
  <a href="https://costardrouge.github.io/orbe/"><b>Try it in your browser</b></a> ·
  <a href="#what-it-does">What it does</a> ·
  <a href="#how-i-think-about-it">Approach</a> ·
  <a href="#install">Install</a> ·
  <a href="#make-it-yours">Make it yours</a> ·
  <a href="#credits">Credits</a>
</p>

Most TVs open on somebody else's priorities: sponsored rows, trailers that play by themselves, a menu that changes every
month. Orbe opens on your apps, the time, and nothing else.

It is my own version of [cleanyourtv](https://github.com/Gathin23/cleanyourtv), the project that takes the ads out of
Android TV and Google TV. Orbe keeps its foundations and redraws the home screen. Every screenshot on this page was taken
on my own TV.

## What it does

### Your apps, as spheres

Round icons in staggered rows, centred on what you actually see of each logo. The sphere in focus lifts, the others stay
put. Three densities, as many pages as you need, and a glass sidebar for apps, sources and settings.

<img src="../docs/orbe/sidebar.jpg" alt="The sphere home on an animated night palette, with the glass sidebar open on Apps, Sources and Settings" width="900">

### A Control Center

Press Settings and glass bubbles come down over whatever is playing: network, Bluetooth, AirPlay, Cast, volume, sources,
sleep timer, light or dark, standby. A bubble shows only what it can read on the TV, and keeps up while it is open.

<img src="../docs/orbe/control-center.jpg" alt="The Control Center: glass bubbles for Wi-Fi, Bluetooth, AirPlay, volume and standby over a dimmed Home" width="900">

### Settings you can see

Open the settings and Home steps back to become its own preview. Every choice shows at once on the real thing, so there is
no Apply button and nothing to imagine.

<img src="../docs/orbe/settings-background.jpg" alt="Home settings: Home shrunk to a live preview on the left, a glass sheet with style, palette, shape and direction on the right" width="900">

### Backgrounds that are drawn, not downloaded

Seven palettes, three gradient shapes and seven slow animations, all drawn by the launcher itself. Light and dark follow
sunrise and sunset, worked out on the TV without asking anyone.

| | |
|---|---|
| <img src="../docs/orbe/aurora-mint.jpg" alt="Aurora animation, mint palette"> | <img src="../docs/orbe/aurora-night.jpg" alt="Aurora animation, night palette"> |
| <img src="../docs/orbe/aurora-lagoon.jpg" alt="Aurora animation, lagoon palette"> | <img src="../docs/orbe/light.jpg" alt="The light appearance"> |

### The air of the house

Next to the clock: the temperature inside, the CO₂, the temperature outside. The CO₂ turns amber at 1000 ppm, when it is
time to open a window. The numbers come from your own Home Assistant, through an optional add-on,
[House Air](../addons/house-air/). A sensor that goes quiet disappears from the screen; it never shows an old number as if
it were new.

<img src="../docs/orbe/house-air.jpg" alt="The House Air add-on listing each room's temperature, humidity, CO₂ and fine particles, with demo values" width="900">

*The values in these screenshots are demo values. The display works on my TV; the link to real sensors is written and
tested, and not yet running in my house.*

## How I think about it

- **The home screen has no internet access.** The launcher does not ask Android for the permission, so it cannot send
  anything anywhere. When something needs the network, it is a separate app that asks for it openly and does one thing.
- **As little trust as possible.** House Air does not hold the keys to Home Assistant. It reads one message, over an
  encrypted connection, and an account that may only read that message is all it needs.
- **Nothing is irreversible.** No root, nothing flashed. The manufacturer's apps are disabled, never uninstalled, and one
  script puts everything back.
- **A fork, not a rewrite.** Each addition is a setting that is off by default, and one theme turns them all on. Upstream's
  improvements can be merged in, and [this page](../docs/orbe/UPSTREAM.md) says how.
- **Judged from the sofa.** A screen is finished when it works with a remote, from three metres away, on the real TV.

I design and test it; the code is written with [Claude Code](https://claude.com/claude-code).

## Install

You need a TV on Android TV or Google TV (Android 8 or newer), a computer on the same network, JDK 17 and the Android SDK
(platform 34, build-tools 34.0.0). There is no ready-made APK: you build your own, in a few commands.

> [!IMPORTANT]
> The install script makes Orbe the default home screen and disables the stock one. Read upstream's
> [safety rules](../PROMPT.md) and [how to go back](../docs/restore.md) first. Orbe has only been tried on one TV, a
> Philips TA5 with Android 14.

Turn on USB or network debugging on the TV, then:

```bash
git clone https://github.com/CostardRouge/orbe
cd orbe
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
```

Build and install the launcher, with your TV's address, then push the theme that gives it Orbe's look:

```bash
TV_HOST=192.168.1.50 HOME_KEY_SERVICE=1 launcher/build-and-install.sh
```

```bash
TV_HOST=192.168.1.50 tools/theme.sh themes/orbe
```

Turn debugging off again when you are done. The [upstream README](../README.md) covers the rest: removing the bloatware,
Windows, the remote's buttons, and more than three hundred tested TVs.

## Make it yours

Most things change on the TV itself: hold OK on the settings button, or open **Settings** in the sidebar. To keep a look
and share it, copy [`themes/orbe/config.json`](../themes/orbe/config.json) and change what you like:

| Key | Values |
|---|---|
| `home_layout` | `spheres` or `grid` |
| `sphere_density` | `airy`, `standard`, `dense` |
| `header_style` | `line` or `classic` |
| `appearance` | `dark`, `light`, `auto` |
| `background` | a colour, a gradient or an animation, with its palette |
| `control_center_size` | `compact`, `medium`, `large` |

Every key is described in [`themes/README.md`](../themes/README.md). Orbe's own screens are in English and French; the
launcher speaks the [other languages](../docs/launcher.md) upstream supports, with Orbe's additions in English.

## Where it stands

Orbe is the home screen of my TV. It is a personal project, shared as it is: the [changelog](../CHANGELOG.md) says what is in
it. Next come the real sensors on the header, more TVs, and screenshots in English. Ideas and bug reports are welcome.

## Credits

Orbe exists because of [cleanyourtv](https://github.com/Gathin23/cleanyourtv) by Gathin and its contributors: the
launcher it starts from, the tools, the safety rules, the tested TV lists and most of the add-ons are theirs. If this
project helps you, give [theirs](https://github.com/Gathin23/cleanyourtv) a star first.

The look owes a lot to tvOS and macOS. Orbe is not affiliated with Apple, Google, Philips or any app shown here; names
and logos belong to their owners. The typeface is [Outfit](https://fonts.google.com/specimen/Outfit), under the SIL Open
Font License.

[MIT licence](../LICENSE), like upstream.
