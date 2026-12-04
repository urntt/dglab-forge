# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each version carries the targeted Minecraft version as build metadata, for example `1.0.0+1.8.9`.

## [Unreleased]

## [1.0.0+1.8.9] - 2026-12-04

### Added

- Port [dglab](https://github.com/urntt/dglab) `1.1.0+26.3` to Minecraft 1.8.9 with Forge: damage and death drive the strength of a DG-LAB Coyote 3.0 through the DG-LAB app's socket control mode, with the hold, decay, low health floor, output multiplier, waveforms and waveform editor, two-player mode, strength HUD, connection state in the pause menu, key bindings, `/dglab` command, and configuration screens of dglab, in English and Simplified Chinese.
- Pair the DG-LAB app by scanning a QR code in game. The connection server runs inside the game on your local network.
- Open the configuration screen from Forge's mod list.
- Add optional [OneConfig](https://modrinth.com/mod/oneconfig) support for OneConfig 0.2.2, the version for Forge 1.8.9. dglab's page in OneConfig shows every setting and stays in sync with `config/dglab.json`, which remains the only place the settings are saved. Its buttons open dglab's own settings, pairing, and waveform screens, which return to the page. The page is in English when the game is set to a language OneConfig cannot draw, such as Chinese.
