# Vexon 1.0.0 — Mobile Font / Keybind Crash Fix

[![License: CC0-1.0](https://img.shields.io/badge/License-CC0--1.0-lightgrey.svg)](LICENSE)
[![Minecraft: 1.21.11](https://img.shields.io/badge/Minecraft-1.21.11-green.svg)](#requirements)
[![Android: arm64-v8a](https://img.shields.io/badge/Android-arm64--v8a-green.svg)](#requirements)

An unofficial **CC0-1.0** compatibility patch for **Vexon 1.0.0** on **Minecraft Java 1.21.11** (Fabric), aimed at **Android arm64 / PojavLauncher**.

> **This is not the Anubis fork.** The attached crash report is from **Vexon** (`com.vexon...`, mod id `vexon`) and does not list Anubis in its mod list. This repository fixes that Vexon crash.

> **Using the Anubis mobile fork?** Its main
> [`Anubis-1.0-Mobile-ARM64.jar`](https://github.com/maltsoup/anubis-mobile-arm64/releases/latest)
> build already embeds this patched Vexon build in one jar. Do not install both
> that jar and a standalone Vexon jar — duplicate mod ids prevent Fabric from
> launching. The Anubis fork also has an `-AnubisOnly.jar` build if you prefer to
> manage Vexon separately.

## The crash

Clicking **Bind: ...** on a module and pressing a key crashed while the ClickGUI was rendering the new label:

```text
java.awt.HeadlessException
    at sun.java2d.HeadlessGraphicsEnvironment.getDefaultScreenDevice(...)
    at sun.font.FontDesignMetrics.getDefaultFrc(...)
    at sun.font.FontDesignMetrics.getMetrics(...)
    at java.awt.Font.getStringBounds(...)
    at com.vexon.util.render.CustomFontRenderer.loadGlyph(CustomFontRenderer.java:85)
    at java.util.HashMap.computeIfAbsent(...)
    at com.vexon.util.render.CustomFontRenderer.drawString(CustomFontRenderer.java:135)
    at com.vexon.gui.ClickGUI.method_25394(ClickGUI.java:366)
```

`CustomFontRenderer` measures every new string with AWT. On this Pojav/Android runtime, AWT reports a non-headless graphics environment but its actual environment is a `HeadlessGraphicsEnvironment`, so `FontDesignMetrics.getDefaultFrc()` asks for the default screen device and throws. The string `Bind: ...` is new, so the glyph cache calls `loadGlyph()` and the render thread dies.

## The fix

- Replaced `Font.getStringBounds(...)` with a `GlyphVector` measured against a screen-independent `FontRenderContext`.
- Replaced `Graphics2D.getFontMetrics().stringWidth(...)` with the same glyph-vector measurement.
- Replaced `Graphics2D.drawString(...)` with a glyph-outline fill, avoiding AWT's text metrics.
- Wrapped glyph-cache loading so a font failure becomes a cache miss instead of an exception.
- Added a last-resort fallback to Minecraft's built-in text renderer if a glyph still cannot be generated.

The module, keybind, ClickGUI, mixin, asset, and config code is otherwise unchanged.

## Download

Get the ready-to-install jar from the [latest release](https://github.com/maltsoup/vexon-mobile-fix/releases/latest):

- `Vexon-1.0.0-Mobile-Fix.jar`
- SHA-256: `2866e8a46cfe679c62d6ee727952636c19182489762e5b20a96ea72a93430024`

## Requirements

- Minecraft Java **1.21.11**
- **Fabric Loader 0.18.4+**
- **Fabric API** for 1.21.11
- **Java 21**
- Android **arm64-v8a** device with **PojavLauncher** (or another environment where AWT is headless)
- Remove the original `Vexon-1.0.0.jar` first — it has the same mod id (`vexon`)

## Install

1. Delete any existing Vexon jar from `mods/`.
2. Put `Vexon-1.0.0-Mobile-Fix.jar` in `mods/`.
3. Launch Minecraft 1.21.11 with Fabric and Java 21.
4. Open the menu (default **RShift**), expand a module, click **Bind: ...**, and press a key.

## What changed

Compared with the official Vexon 1.0.0 jar:

| Entry | Change |
|---|---|
| `com/vexon/util/render/CustomFontRenderer.class` | Headless-safe measurement/drawing and fallback |
| `com/vexon/util/render/HeadlessFontMetrics.class` | Added helper |
| `META-INF/MANIFEST.MF` | Added `Vexon-Mobile-Fix: headless-awt-font` |

All other **228** file entries are byte-identical to the original jar.

## Verification

- Original jar SHA-256: `9b641e6c0fb86679e8f24a14cc89f417bd330049c6e44248da0198c406891684`
- Patched jar SHA-256: `2866e8a46cfe679c62d6ee727952636c19182489762e5b20a96ea72a93430024`
- `unzip -t` reports no errors.
- Patched class passes JVM verification with `-Xverify:all`.
- Headless integration test: `getWidth("Bind: ...")` returns `23`; `loadGlyph("Bind: ...")` returns a glyph (draw size `26x10`).
- Forced-loader-failure test: cache lookup returns `null` and the fallback path does not throw.

**Not yet tested on a physical Android device.** If it still crashes, open an issue with the device model, Android version, PojavLauncher version, renderer, Java runtime, and full `latest.log`.

## Repository layout

| Path | Contents |
|---|---|
| `build/PatchVexon.java` | ASM patcher for `CustomFontRenderer` |
| `build/HeadlessFontMetrics.java` | Headless-safe metrics/drawing helper |
| `build/build-fix.sh` | Reproducible build script |
| `build/lib/` | ASM 9.11.1 jars and license |
| `build/licenses/` | Apache-2.0 and JSON license texts |
| `docs/crash-analysis.md` | Root-cause write-up |
| `SHA256SUMS.txt` | Checksums for the shipped jar and build dependencies |

## Building

See [`build/README-build.md`](build/README-build.md). Short version:

```bash
cd build
./build-fix.sh "/path/to/Vexon-1.0.0.jar"
```

The script verifies the original jar's SHA-256 before patching. The prebuilt jar is attached to the release rather than committed to git.

## Reporting a crash

Open an issue with:

- device model, Android version, and ABI (`arm64-v8a`)
- PojavLauncher version, renderer, and allocated RAM
- Java runtime version
- the full `latest.log` and crash report

Look for `HeadlessException`, `FontDesignMetrics`, `CustomFontRenderer`, or `HeadlessFontMetrics` in the log.

## Credits and license

- Original **Vexon 1.0.0** by **3000IQPlay the haxor**; its `fabric.mod.json` declares **CC0-1.0**.
- This patch is released under **CC0-1.0** as well; see [`LICENSE`](LICENSE).
- Bundled runtime libraries: **DiscordIPC** (Apache-2.0) and **JSON in Java** (JSON License); see [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md).
- Build-time **ASM 9.11.1** is BSD-3-Clause; see `build/lib/ASM-LICENSE.txt`.
- Not affiliated with 3000IQPlay, Trillium Solutions, Mojang, or the PojavLauncher team.
