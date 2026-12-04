# dglab

A simple client-side Forge mod for Minecraft: Java Edition 1.8.9 that reflects in-game experiences to DG-LAB devices.

When your player takes damage or dies, the mod raises the output strength of a DG-LAB Coyote 3.0 through the DG-LAB app's socket control mode, then lets it decay again. The mod talks to the app on your phone over your local network; the app keeps talking to the device over Bluetooth.

This is the Minecraft 1.8.9 Forge version of [dglab](https://github.com/urntt/dglab), the Fabric mod for current Minecraft versions.

## Safety and risks

**This mod drives an electrical stimulation device from game events. Read this section before you use it.**

- **Physical safety.** Read and follow the manual of your DG-LAB device first. Never place electrodes on the chest or near the heart, on the head, or on the neck. Do not use the device if you have a pacemaker or another implanted electronic device, a heart condition, or epilepsy, or if you are pregnant. Set the strength limits in the DG-LAB app before you play and start low: the mod never exceeds those limits, but within them the strength can rise suddenly, for example after an explosion, a fall, or a death. Turning **DG-LAB Output** off sets both channels to zero, but the controls and the power button of the device itself are always the last resort.
- **Software failure.** If the game freezes or crashes, or the network connection drops, the strength can stay where it was. Lower it in the app or on the device.
- **Multiplayer.** The mod sends nothing to Minecraft servers and does not change gameplay. However, other players and server events hurt your player and therefore decide your output strength.
- **Network.** The mod opens an unencrypted WebSocket port on your local network for the DG-LAB app to connect to. Use it only on networks you trust and never forward the port to the internet.
- **Unofficial.** This project is not affiliated with or endorsed by DG-LAB. It is provided under the MIT license without warranty of any kind; you use it at your own risk.

Only a simulated app was available while developing this mod. Treat the first session with a real device as a test: use low limits.

## Installation

1. Install [Minecraft Forge](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.8.9.html) for Minecraft 1.8.9.
2. Download the jar from this repository's [Releases](https://github.com/urntt/dglab-forge/releases) page.
3. Put the jar into your `.minecraft/mods` folder.

[OneConfig](https://modrinth.com/mod/oneconfig) is optional. When installed, it shows all of dglab's settings in its own menu; see [OneConfig](#oneconfig). For Forge 1.8.9, OneConfig comes as a small bootstrap jar that downloads OneConfig when the game starts, and mods that use OneConfig include it.

You also need a DG-LAB Coyote 3.0 and the DG-LAB app on a phone that is on the same network as your computer.

## Pairing

1. Connect the Coyote to the DG-LAB app as usual and set the strength limits of both channels in the app.
2. In Minecraft, open the mod's configuration screen and choose **Pair Device...**. The screen shows a QR code.
3. In the DG-LAB app, open **SOCKET control** and scan the code. The pairing screen shows when the app is connected, and the HUD then shows both channels' strength. While no app is connected, the HUD stays empty and the pause menu says "DG-LAB: not connected".

The first time, your operating system may ask whether Java may accept network connections; allow it for private networks. If the phone cannot connect, the QR code may point to the wrong network: choose the right address under **Connection Settings...**.

The code is different after every game start, so the app has to scan it again. One app is connected at a time: an app that scans the code takes the place of the one connected before.

## Usage

### What the mod does

Each of the device's two channels follows the same rules, with its own numbers:

- **Damage** adds strength: the damage in points (half hearts) times a factor, rounded down, but at least 1.
- After damage, the strength is **held** for a while. More damage restarts the hold time.
- Then the strength **decays** in steps, down to a **floor** that grows with the share of health you have lost. At full health the floor is zero.
- **Death** adds a fixed amount on top.
- A **damage waveform** plays during the hold time, and a **recovery waveform** while strength remains.

Leaving the world, turning **DG-LAB Output** off, or stopping the connection server sets both channels to zero.

### Opening the settings

- **Mods → dglab → Config** in Forge's mod list.
- The **Open dglab Settings** key binding.
- The `/dglab settings` command.

### Key bindings

All key bindings are in **Options → Controls**, in the **dglab** category, and are unbound by default.

- **Open dglab Settings** opens the configuration screen.
- Every on/off setting has its own key, named **Toggle** followed by the setting's name. Pressing it flips the setting, saves it, and shows the new state above the hotbar.

### Settings

All settings are saved to `config/dglab.json` as soon as you change them.

Every slider has a **Reset** button next to it that puts it back to its default, and every settings page has a **Reset Page** button that does so for everything on that page. On the pages that have **Done** and **Cancel** buttons, a reset is saved by **Done** like any other change there. Key bindings are reset in the game's own controls screen.

On/off settings, each with a toggle key:

| Setting | Default | Meaning |
| --- | --- | --- |
| DG-LAB Output | On | The master switch. While it is off, both channels stay at zero and game events are ignored. |
| Connection Server | On | Whether the server the app connects to is running. It starts with the game. |
| Channel A, Channel B | On | Whether the channel reacts to game events. Turning one off sets it to zero. |
| Damage Response | On | Whether damage raises the strength. |
| Death Response | On | Whether death raises the strength. |
| Low Health Floor | On | Whether the strength stops decaying at the floor. |
| Strength HUD | On | Whether both channels' strength is shown on screen while an app is connected. Without an app, the pause menu says so instead. |
| Show Limits in HUD | Off | Whether the HUD also shows the limits set in the app. |
| Two-Player Mode | Off | See below. |

Strength settings, separate for each channel:

| Setting | Default | Range | Meaning |
| --- | --- | --- | --- |
| Strength per Damage Point | 3.0 | 0 to 20 | Strength added per point of damage. At 0, damage is ignored. |
| Hold After Damage | 2.5 s | 0 to 6 s | How long the strength stays up before it decays. |
| Decay Interval | 0.25 s | 0.05 to 6 s | Time between two decay steps. |
| Decay Step | 1 | 0 to 20 | Strength removed per step. At 0, the strength never decays. |
| Strength Added on Death | 50 | 0 to 200 | Added on death, on top of the fatal damage. |
| Hold After Death | 2.5 s | 0 to 6 s | How long the strength stays up after death. |
| Low Health Floor | 40 | 0 to 200 | The floor when all health is lost. At half health the floor is half of it. |

Other settings:

- **Output Multiplier** scales the strength that damage, death, and the floor produce on both channels, from 0% to 1000%. It is 100% by default, and at 0% game events produce no output. The slider moves in steps of 1%; hover over a slider and use the arrow keys, or `/dglab multiplier`, for an exact value. However large it is, the strength stays within the limits set in the app.
- **HUD X, HUD Y** place the HUD, from one screen edge (0%) to the opposite one (100%).
- **Connection Settings...** changes the port the server listens on (9999 by default) and the address and port in the QR code.
- **Waveforms...** chooses the waveform of each channel after damage and during recovery: a built-in one or **Custom**. **Edit Custom Waveform...** opens an editor with one row per 25 ms. A row is either set by hand or interpolated between the nearest hand-set rows. The editor copies and pastes waveform code in the hexadecimal form other DG-LAB tools use. A waveform is at most 8 seconds long.

### OneConfig

With [OneConfig](https://modrinth.com/mod/oneconfig) installed, dglab appears in OneConfig's mod list, which opens with Right Shift or `/oneconfig`. Its page has every setting described above, including the connection settings, with durations in seconds. Its **dglab Settings**, **Pair Device...**, and **Waveforms...** buttons open dglab's own screens, and leaving those screens returns to dglab's page in OneConfig.

OneConfig and dglab stay in sync while the game runs: a change made in OneConfig is saved to `config/dglab.json` at once, and a change made in dglab's own screens, with a toggle key, or with `/dglab` shows in OneConfig right away. Some details:

- `config/dglab.json` stays the only place dglab's settings are saved. OneConfig keeps no copy of them, so switching OneConfig profiles does not change them.
- A new listen port takes effect one second after you stop typing it, so the server does not restart for every digit. A QR code address that is not a valid host name or IP address, or a second player's name that is not a valid player name, is not saved.
- Switching dglab off or on with the toggle on its card in OneConfig's mod list flips the **DG-LAB Output** master switch.
- This version of OneConfig has no reset buttons. Use the **Reset** buttons in dglab's own screens, which **dglab Settings** opens.
- OneConfig's own menu is in English, and its fonts have no Chinese characters, so dglab's page in OneConfig is in English when the game is set to Chinese. dglab's own screens follow the game's language.

### Two-player mode

Two-player mode lets a second player drive channel B. It only works while you host a world opened to LAN, because only the host knows the other player's health. While the player named under **Two-Player Settings...** is in your world, your health drives channel A and theirs drives channel B. Optionally, channel B gains strength when that player leaves the world alive.

### Commands

The `/dglab` client command offers the same functions from the chat:

| Command | Effect |
| --- | --- |
| `/dglab` or `/dglab status` | Shows the state of the connection and both channels. |
| `/dglab settings`, `/dglab pair` | Opens the configuration screen or the pairing screen. |
| `/dglab server start`, `/dglab server stop` | Starts or stops the connection server. |
| `/dglab strength get`, `/dglab strength set <a> <b>` | Shows or sets both channels' strength. |
| `/dglab multiplier`, `/dglab multiplier <percent>` | Shows or sets the output multiplier. |
| `/dglab toggle <setting>` | Flips an on/off setting. |
| `/dglab config get`, `/dglab config set <option> <a> <b>` | Shows the strength settings, or sets one for both channels. Times are in ticks. |
| `/dglab test <slot>` | Plays a waveform slot once. |

## Development

Gradle runs on the JDK version set by `gradle_jdk_version` in `gradle.properties`. It compiles and runs the mod with the Java version set by `java_version` (Java 8, which Minecraft 1.8.9 requires), and downloads that JDK automatically if it is not installed.

Build the mod and run the unit tests, which cover the protocol, the strength rules, the configuration file, the QR code, and the connection server with a simulated DG-LAB app:

```bash
./gradlew build
```

The jar is written to `build/libs/`.

Start the game with the mod:

```bash
./gradlew runClient
```

Run the client game test. It starts Minecraft, creates a test world, connects a simulated DG-LAB app to the mod, and checks damage, death, the key bindings, the commands, and the screens:

```bash
./gradlew runClientGameTest
```

Run it again with OneConfig, which the test setup downloads when the game starts, to also check dglab's page in OneConfig:

```bash
./gradlew runClientGameTest -PoneConfigRuntime=true
```

The same property also starts `./gradlew runClient` with OneConfig.

The game test needs a display. On a headless Linux machine, run it under Xvfb with Mesa's OpenGL driver and `xrandr`, which the game's LWJGL 2 needs (`xvfb`, `libgl1-mesa-dri`, and `x11-xserver-utils` on Ubuntu):

```bash
xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runClientGameTest
```

Screenshots taken by the test are saved to `build/run/clientGameTest/screenshots/`.

The tests cannot reach a real device. Changes to the protocol or to what is sent need a check with real hardware.

The mod icon, the same as dglab's, is drawn in `src/main/resources/assets/dglab/icon.svg`. Forge's mod list and OneConfig read `icon.png` next to it, which is rendered from the SVG with librsvg (`librsvg2-bin` on Ubuntu). After changing the SVG, render the PNG again:

```bash
rsvg-convert -w 128 -h 128 src/main/resources/assets/dglab/icon.svg -o src/main/resources/assets/dglab/icon.png
```

## License

[MIT](LICENSE)

The mod jar bundles the [QR Code generator library](https://www.nayuki.io/page/qr-code-generator-library) by Project Nayuki, also under the MIT license.

The behavior is modeled on the [DG_LAB](https://github.com/CaiJi-ikun/DG_LAB) mod by CaiJi-ikun; no code is shared with it.
