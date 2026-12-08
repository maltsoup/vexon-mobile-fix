# Third-party licenses

The release jar is a modified build of **Vexon 1.0.0**. The original
`fabric.mod.json` declares the project under **CC0-1.0**:

> `"license": "CC0-1.0 (I approve of this license)"`

The patch source in this repository is also released under **CC0-1.0**.
See `LICENSE` for the full CC0 1.0 legal code.

Vexon embeds two libraries inside `META-INF/jars/`:

| Library | Version | License | Copyright / source |
|---|---|---|---|
| DiscordIPC | `e29d6d8` | Apache-2.0 | [jagrosh/DiscordIPC](https://github.com/jagrosh/DiscordIPC) |
| JSON in Java | `20171018` | JSON License | [json.org](https://www.json.org/license.html), Copyright (c) 2002 JSON.org |

Full texts:

- `build/licenses/Apache-2.0.txt` — Apache License 2.0
- `build/licenses/JSON-LICENSE.txt` — JSON License

The build uses **ASM 9.11.1**, which is BSD-3-Clause:

- `build/lib/asm-9.11.1.jar`
- `build/lib/asm-tree-9.11.1.jar`
- `build/lib/ASM-LICENSE.txt`

Vexon also depends on **Fabric API** (Apache-2.0) and **Fabric Loader**
(Apache-2.0), but those are not bundled in the jar. Minecraft is proprietary
software owned by Mojang/Microsoft; no Minecraft code is included here.
