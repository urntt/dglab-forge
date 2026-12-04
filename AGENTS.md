# AGENTS.md

Instructions for AI coding agents working in this repository. `CLAUDE.md` imports this file, so keep all agent guidance here.

## Project

`dglab` is a client-side [Forge](https://files.minecraftforge.net/) mod for Minecraft: Java Edition 1.8.9 that reflects in-game experiences, such as taking damage or dying, to a DG-LAB Coyote 3.0 e-stim device through the DG-LAB app's socket control mode.

It is the 1.8.9 Forge counterpart of [urntt/dglab](https://github.com/urntt/dglab), the Fabric mod for current Minecraft versions, in the same way that [urntt/nojumpdelay-forge](https://github.com/urntt/nojumpdelay-forge) is the counterpart of urntt/nojumpdelay. The first version ported the behavior of dglab `1.1.0+26.3`. Consult urntt/dglab for the intended behavior and keep the mods consistent where they overlap; its code targets a different loader and Minecraft version, so port the logic rather than copying files. The build, tests, CI, and release process follow urntt/nojumpdelay-forge.

The behavior is modeled on [CaiJi-ikun/DG_LAB](https://github.com/CaiJi-ikun/DG_LAB), which is licensed under GPL-3.0 while this project is MIT. That repository may be read to understand behavior, but never copy its source code, strings, or waveform data into this one.

## Project decisions

These decisions are settled. Do not deviate from them without the user's explicit approval.

### Minecraft and toolchain

- The only target is Minecraft 1.8.9 with Forge 11.15.1.2318, the final Forge build for 1.8.9. This repository is never ported to other Minecraft versions; newer versions are covered by urntt/dglab.
- `gradle.properties` is the single source of truth for the mod, Minecraft, Forge, MCP mappings, Gradle plugin, bundled library, OneConfig, test library, and Java versions. `settings.gradle.kts`, `build.gradle.kts`, `mcmod.info`, `version.properties` (where Forge reads the mod version), and the CI workflows read them from there; do not restate them elsewhere. The one exception is `@Mod(acceptedMinecraftVersions = "[1.8.9]")`, which must be a compile-time constant and repeats the fixed target.
- Java: the mod is compiled for and runs on Java 8 (`java_version`), which Gradle provisions as a toolchain. Gradle itself runs on a newer JDK (`gradle_jdk_version`), because Loom requires it.
- Build setup: Essential's fork of Architectury Loom (the `gg.essential.loom` plugin) with MCP `stable_22` mappings and the Gradle Kotlin DSL, as in urntt/nojumpdelay-forge. GradleUp's Shadow plugin bundles the QR code library into the jar, and `remapJar` takes Shadow's jar as its input.
- Pin every plugin version to a release; do not use dynamic versions.

### Identity

| Item | Value |
| --- | --- |
| Mod ID | `dglab` |
| Display name | `dglab` |
| Maven group | `com.urntt` |
| Base package | `com.urntt.dglab` |
| Version format | `<SemVer>+1.8.9`, for example `1.0.0+1.8.9` |
| License | MIT |

The mod version itself follows [Semantic Versioning](https://semver.org/); the `+1.8.9` suffix is build metadata naming the Minecraft version. Version numbers start at `1.0.0`, independent of urntt/dglab's releases.

### Distribution

- Releases are published only as GitHub Releases. Do not publish to Modrinth, CurseForge, or any other mod platform, and do not add publishing tooling for them.
- `README.md` must keep a clearly visible "Safety and risks" section. It covers physical safety (this mod drives an electrical stimulation device), software failure, multiplayer (other players and server events decide the output), the unencrypted LAN port, and the fact that the mod is unofficial and comes without warranty. The pairing screen and the message shown when a device binds repeat the short form of that warning.

### Scope and behavior

- Client-only: `@Mod(clientSideOnly = true, acceptableRemoteVersions = "*")`. There is no Minecraft server component, the mod sends nothing to Minecraft servers, and it does not change gameplay.
- The mod talks to the DG-LAB app, not to the device: it hosts a WebSocket server that implements the app's socket control protocol, and the app connects by scanning a QR code shown in game. Bluetooth is out of scope.
- The terminal and app IDs used for pairing are random for every game start. One app is bound at a time; an app that binds with the right terminal ID replaces the one bound before, whose device is set to zero first.
- The connection server closes a connection with a WebSocket close frame and keeps reading until the app closes it, or for at most a second. Closing the socket at once while the app's reports are still unread makes the operating system reset the connection, which can discard the last commands sent to the app, such as the ones that set its device to zero.
- Only the local player's health drives the output. In two-player mode, which only works while this client hosts a world opened to LAN, the local player drives channel A and one named player drives channel B.
- `DgLabController` is the single owner of the output state: it combines the configuration, the connection, and the game events every client tick.
- Strength rules, per channel: damage adds strength and starts a hold period; after the hold the strength decays in steps down to a floor that scales with lost health; death raises the strength by a fixed amount. The strength never exceeds the limit set in the app.
- The output multiplier, a percentage from 0 to 1000, scales every strength the rules produce on both channels: what damage, death, and a leaving second player add, and the floor. Times and the decay step are not scaled.
- Waveforms: a damage waveform loops during the hold period and a recovery waveform loops while the strength decays. Each of the four slots (channel A or B, damage or recovery) holds either a built-in preset or a custom waveform made in the waveform editor.
- The HUD shows the strengths only while an app is bound. Otherwise it stays empty, and the pause menu shows the state of the connection ("not connected", "port unavailable") at the HUD's position. The HUD's on/off setting hides both.
- Safety behavior: turning the master switch off, leaving the world, or stopping the connection server sets both channels to zero and clears the queued waveforms. Forge 1.8.9 has no event for the game shutting down, so a JVM shutdown hook closes the connection server, which sets both channels to zero first.
- Every on/off setting is a `ToggleSetting`. Each has an entry on the configuration screen and its own key binding, unbound by default; pressing it flips the setting, saves it, and shows the new state on the action bar (`GuiIngame.setRecordPlaying`, which vanilla 1.8.9 uses for action bar messages). Numeric settings have no key binding.
- A further key binding, also unbound by default, opens the configuration screen. The "Config" button in Forge's mod list (`DgLabGuiFactory`) and the `/dglab settings` command open it too.
- With OneConfig installed, its menu shows every setting, including the connection settings, on one page. OneConfig is a live view of `DgLabConfig`, never a second store:
  - `DgLabOneConfig` overrides `load` and `save`, so OneConfig neither reads nor writes a file for it and its profiles do not apply. The file name it is registered with, `dglab-oneconfig.json`, must differ from `dglab.json`.
  - Every option is one of OneConfig's widgets whose `get` and `set` read and write `DgLabConfig` through `compat.OneConfigView`, which converts values (seconds instead of ticks, a waveform as an index) and does not reference OneConfig, so it is unit tested. OneConfig's widgets read their value every frame, so they always show the current settings. Writing a value that is invalid or already stored does nothing, because OneConfig's number fields write on every frame while they have the focus.
  - All options are in one category whose name is empty, because OneConfig's screen remembers the category it shows by name; the sections are subcategories. Names and descriptions are translated when the page is built, and it is built again whenever the game reloads its resources, which it does when the language changes.
  - OneConfig 0.2.2 draws text with its own fonts, which have the characters of European scripts only, and its own interface is English only. When a text of the page has a character OneConfig cannot draw (`OneConfigView.isDrawable`), as in Chinese, the whole page is built in English instead.
  - A listen port typed in OneConfig is applied one second after the last change, so the server does not restart for every digit.
  - The switch on the mod's card in OneConfig's mod list is OneConfig's `enabled` field, kept equal to the master switch.
  - OneConfig 0.2.2 has no reset buttons and no link back to a mod's own screen, so the page has buttons that open the mod's configuration screen, the pairing screen, and the waveform screen. Those screens return to the page by opening it again the way its mod card does (`Config.openGui()`), not to the OneConfig screen they came from: with OneConfig's default "smart reset", that screen shows OneConfig's mod list instead once it has been closed for 15 seconds, and pairing takes longer.
- Every change is saved to the configuration file immediately.
- Resetting follows vanilla's controls screen: every slider has its own "Reset" button (`controls.reset`), disabled while the slider is at its default, and every settings page has a "Reset Page" button in its footer for everything on that page. Pages that save immediately extend `DgLabOptionsScreen`, which provides both; on the pages with "Done" and "Cancel" (`FormScreen`), a reset only fills in the defaults. The samples in the waveform editor are data without defaults, so the editor only has the page button, which loads the slot's default preset.
- The `/dglab` client command, registered with Forge's `ClientCommandHandler`, exposes status, pairing, the connection server, strength, the output multiplier, the toggles, the per-channel numbers, and waveform tests. `settings` and `pair` open their screen on the next tick, after the chat screen has closed.

### Localization

- All user-facing text, including key binding names, the key binding category, action bar messages, command feedback, the HUD, and the configuration screens, uses translation keys. Never hard-code display strings. On/off labels and the "Reset", "Done", and "Cancel" buttons reuse vanilla's `options.on`, `options.off`, `controls.reset`, `gui.done`, and `gui.cancel`.
- The keys and their English and Simplified Chinese texts follow dglab's `en_us.json` and `zh_cn.json`, minus the keys this port does not use (Mod Menu and narration), plus the keys only the OneConfig 0.2.2 page needs.
- Provide translations in `assets/dglab/lang/en_US.lang` and `zh_CN.lang` (the 1.8.9 `.lang` format), and keep both complete whenever a translation key is added or changed. `TranslationsTest` checks that both have the same keys and placeholders and contain every key the code uses, and that OneConfig can draw every English text, which its page falls back to.
- The description in `mcmod.info` is English only, because Forge does not translate mod metadata.

### Dependencies

- Required: Minecraft Forge only.
- Optional: [OneConfig](https://modrinth.com/mod/oneconfig), approved by the user, in its legacy 0.2.2 line, the only one released for Forge 1.8.9 (players install Polyfrost's OneConfig bootstrap jar, which downloads OneConfig when the game starts, or a mod that ships it). The build only compiles against its API jar from Polyfrost's Maven repository (`modCompileOnly`, without its dependencies); it is never bundled. OneConfig is LGPL-3.0 with additional terms, so it is neither bundled nor modified, and the mod stays MIT. OneConfig classes may only be referenced from the `com.urntt.dglab.compat.oneconfig` package, which the mod enters only when `Loader.isModLoaded("oneconfig")`, so the mod loads and works normally without it.
- Test-only: Polyfrost's launch wrapper (`oneconfig_wrapper_version`), loaded into the development client together with its `--tweakClass` only with `-PoneConfigRuntime=true`. It downloads OneConfig from Polyfrost when the game starts.
- Bundled: [`io.nayuki:qrcodegen`](https://www.nayuki.io/page/qr-code-generator-library) (MIT) draws the pairing QR code. It is the one approved exception to the no-extra-dependencies rule; it has no dependencies of its own and does not depend on Minecraft. Shadow includes it in the mod jar relocated to `com.urntt.dglab.shadow.qrcodegen`, because all 1.8.9 mods share one class loader, and its license is shipped as `LICENSE_qrcodegen`. In the development client the original jar is on the classpath, and Forge logs an error because it cannot read the jar's `module-info.class`; the shipped jar has none.
- The WebSocket server uses the Netty 4.0.23 HTTP codec that Minecraft 1.8.9 bundles. Do not add a WebSocket library.
- Test only: ZXing decodes the generated QR code in the unit tests and the client game test. It must not be shipped.
- Configuration is hand-written without a config library: a JSON file in Forge's config directory, serialized with the Gson bundled with Minecraft. Configuration screens use vanilla widgets. Do not use Forge's `Configuration` or `GuiConfig`.
- Code must work with the libraries bundled with Minecraft 1.8.9 (for example Netty 4.0.23, Guava 17, Gson 2.2.4, and Log4j 2) and with the Java 8 language level.
- Do not add other dependencies without the user's explicit approval.

### Implementation

- Language: Java only.
- Source sets: `src/main` holds the mod, `src/test` the JUnit tests, `src/testFixtures` `FakeDgLabApp`, a stand-in for the DG-LAB app that speaks the socket protocol over a real WebSocket and that both test suites use, and `src/gametest` a development-only test mod that only the `runClientGameTest` task loads. Forge finds a development mod's assets next to its classes, so the build puts resources into the classes directory. The game test's `ScreenAccess` and `OneConfigAccess` live in the `screen` and `compat.oneconfig` packages to reach package-private members there.
- No Mixin and no access transformer. Health is observed by `feedback.HealthPacketListener`, a Netty handler added to each connection's pipeline right before vanilla's `packet_handler` when Forge reports the connection. It reads every `S06PacketUpdateHealth`, the values `EntityPlayerSP.setPlayerSPHealth` receives, in singleplayer and multiplayer alike, and starts a new baseline on `S01PacketJoinGame` and `S07PacketRespawn`, which create a new player. Ask the user before introducing Mixin for any future feature, since Forge 1.8.9 does not ship it and the mod would have to bundle it.
- Events from network threads (the connection server and the health listener) reach the client thread through `ClientThreadQueue`, a lock-free queue drained at the start of each client tick, in the order they happened. Do not use `Minecraft.addScheduledTask` from network threads, because it can block on the task queue's lock.
- `feedback.StrengthController` and the `protocol` and `waveform` packages must not reach into the running game (no `Minecraft`, world, or player access), so that the rules can be tested without a world. `DgLabController` and `SecondPlayerMonitor` do that part.
- The icon is the same as dglab's. It is drawn in `src/main/resources/assets/dglab/icon.svg`, its single source. `icon.png`, which Forge's mod list (`logoFile` in `mcmod.info`) and OneConfig read, is rendered from it at 128×128 with the command in `README.md`. Edit the SVG, never the PNG, render the PNG again in the same change, and keep both identical to dglab's.

### Testing

- The JUnit tests in `src/test` cover everything that needs no game: the protocol, waveforms, the configuration file (defaults, repairs, unreadable files), the health tracking, the strength rules tick by tick, the two-player rules, the output multiplier, the pause menu's status, the QR code (decoded with ZXing), the connection server against `FakeDgLabApp` (rejections, takeover, a port in use), the OneConfig value mapping, and the translations. `./gradlew build` runs them.
- The client game test in `src/gametest` starts Minecraft and, in a superflat singleplayer world with `FakeDgLabApp` connected, checks the defaults, the pause menu's connection state, damage, hold, decay and floor, death and respawn, every key binding, the connection server switch, the commands, the reset buttons, every screen in both languages at GUI scales 1 and 2 (with screenshots), the QR code read back from a screenshot, the waveform editor, and leaving the world. With OneConfig installed it then checks the OneConfig page on the title screen: that OneConfig stores nothing, changes in both directions, the listen port delay, the card switch, the buttons and the return to the page after OneConfig's reset time, the English page in Chinese, and screenshots of OneConfig in both languages. Run it with `./gradlew runClientGameTest`, which starts from a fresh run directory and fails if the game exits with a non-zero code.
- Run the client game test twice: without extra mods, and with `-PoneConfigRuntime=true`; CI does both.
- A slow client runs several ticks per frame, so the test thread can miss ticks between two waits. Measure durations with the context's tick counter, never by counting waits.
- There is no dedicated-server test: multiplayer uses the same health packets as singleplayer, and the two-player rules are covered by the unit tests.
- No real device is available to the tests, and neither is a second player, so two-player mode is only covered at the level of its rules. Changes to the protocol or the output must be reported to the user as needing a check on real hardware.
- Keep both test suites passing and extend them when behavior changes. A successful build does not prove that the mod reacts to the game; only the client game test does.
- `README.md` describes how to run the tests, including on a headless machine.

### CI, releases, and changelog

- GitHub Actions (`.github/workflows/build.yml`) builds the project, runs the unit tests and the client game test without extra mods and with OneConfig on every push and pull request, and uploads the jar and both sets of screenshots.
- Maintain `CHANGELOG.md` following [Keep a Changelog](https://keepachangelog.com/). Record every user-visible change under `Unreleased` in the same change that introduces it.
- `.github/workflows/release.yml` builds the mod and publishes a GitHub Release for the project version, with the jar attached and the matching `CHANGELOG.md` section as release notes. It runs when a tag `v<version>` (for example `v1.0.0+1.8.9`) is pushed, or when started manually on a branch, in which case it creates that tag on the branch's latest commit. It fails if a pushed tag does not match the project version, if the changelog has no section for the version, or if the release already exists.
- Release only when the user asks. To release, set `mod_version` in `gradle.properties`, rename `Unreleased` in `CHANGELOG.md` to `[<version>] - <YYYY-MM-DD>` above a new empty `Unreleased` section, commit, and push. Then start the release workflow on `main`. Claude Code cloud sessions cannot push tags, so start the workflow through the GitHub Actions API instead.

## Engineering principles

- Fix root causes, not symptoms. Diagnose the underlying cause before implementing a permanent fix. If an immediate mitigation is necessary, treat it as temporary and follow through with a root-cause fix.
- Prefer configuration-driven design for values that are expected to vary by environment, deployment, or product requirements. Avoid unexplained or duplicated magic values, but do not introduce configuration where a well-named constant is the clearer source of truth.
- Preserve a single source of truth and clear ownership for data, state, configuration, business logic, and authoritative documentation. Avoid duplicating canonical information across multiple locations.
- Do not maintain parallel legacy and replacement implementations without an explicit migration and removal plan.

## Documentation

- Keep documentation aligned with the code. When a code change affects documented behavior, APIs, architecture, configuration, workflows, or usage, update the relevant documentation in the same change.
- Keep each document's responsibility clear. For example, use `README.md` for project overview and usage, and `VISION.md` for product direction, architectural principles, or long-term decisions.
- Always specify a language identifier for fenced code blocks in Markdown.

## Language

- Communicate with the user in Chinese, including explanations, progress updates, and user-facing planning.
- Use English for development artifacts, including source code, comments, docstrings, documentation, READMEs, Git branch names, commit messages, and other deliverables intended to live in the repository.

## Git

- Do not change or override the Git author or committer identity. When an identity must be configured for commits created during the task, use:
  - Name: `urntt`
  - Email: `urntts@gmail.com`
- Do all actions on the user's behalf. Do not rewrite existing commit authorship unless explicitly requested. Do not add `Co-Authored-By` trailers or session links to commit messages or pull request descriptions.
- Develop on `main` and push directly to it. Branches and pull requests are not required.
- Because changes land on `main` without review, make sure `./gradlew build` and the client game test pass locally before pushing.
- If a branch is used, give it a category-based prefix that reflects the purpose of the change, such as `feat/`, `fix/`, `refactor/`, `docs/`, `test/`, or `chore/`.
- Follow the [Conventional Commits](https://www.conventionalcommits.org/) specification for commit messages.
