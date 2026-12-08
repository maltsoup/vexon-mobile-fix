# Building the Vexon mobile font fix

## Prerequisites

- **JDK 17 or newer** (`javac`, `java`)
- `sha256sum`, `unzip`
- The official **Vexon 1.0.0** jar for **Minecraft 1.21.11**

The official jar used for this release has:

```text
SHA-256: 9b641e6c0fb86679e8f24a14cc89f417bd330049c6e44248da0198c406891684
Size:    835.7 KB
```

It is distributed through Trillium Solutions and mirrors such as 9Minecraft /
MCModsHub. The build script refuses to patch any other jar.

## Build

```bash
cd build
./build-fix.sh "/path/to/Vexon-1.0.0.jar"
```

The output defaults to `../Vexon-1.0.0-Mobile-Fix.jar`. You can pass a second
argument to choose another path:

```bash
./build-fix.sh "/path/to/Vexon-1.0.0.jar" "/tmp/Vexon-fixed.jar"
```

The script:

1. Verifies the input SHA-256.
2. Compiles `PatchVexon.java` and `HeadlessFontMetrics.java` with the bundled
   ASM 9.11.1 jars.
3. Rewrites `CustomFontRenderer.class` and adds `HeadlessFontMetrics.class`.
4. Preserves every other jar entry byte-for-byte.
5. Tests the resulting zip and prints its SHA-256.

A rebuild may produce a different hash if you use a different JDK or ZIP
implementation. The release jar hash is:

```text
2866e8a46cfe679c62d6ee727952636c19182489762e5b20a96ea72a93430024
```

## Manual build

If you prefer to run the steps yourself:

```bash
mkdir -p /tmp/vexon-fix/classes
ASM_CP="lib/asm-9.11.1.jar:lib/asm-tree-9.11.1.jar"

javac --release 17 -cp "$ASM_CP" -d /tmp/vexon-fix/classes \
  PatchVexon.java HeadlessFontMetrics.java

java -cp "/tmp/vexon-fix/classes:$ASM_CP" \
  PatchVexon "/path/to/Vexon-1.0.0.jar" "/tmp/Vexon-1.0.0-Mobile-Fix.jar"
```

## What the patcher changes

`PatchVexon.java` uses the ASM tree API to edit only these methods of
`com/vexon/util/render/CustomFontRenderer`:

| Original call | Replacement |
|---|---|
| `Font.getStringBounds(String, FontRenderContext)` | `HeadlessFontMetrics.getStringBounds(Font, String, FontRenderContext)` |
| `Graphics2D.drawString(String, int, int)` | `HeadlessFontMetrics.drawString(Graphics2D, String, int, int)` |
| `Graphics2D.getFontMetrics()` | `HeadlessFontMetrics.getFontMetrics(Graphics2D)` |
| `LinkedHashMap.computeIfAbsent(...)` | `HeadlessFontMetrics.computeIfAbsent(...)` |

The null-glyph branch in `drawString` is also changed to call
`HeadlessFontMetrics.drawFallback(...)`, which uses Minecraft's built-in text
renderer through reflection. If a glyph cannot be generated, the label is still
drawn instead of disappearing or crashing the render thread.

No Mixin, module, asset, or configuration class is touched.

## Verify a build

```bash
unzip -t Vexon-1.0.0-Mobile-Fix.jar
unzip -p Vexon-1.0.0-Mobile-Fix.jar META-INF/MANIFEST.MF
javap -p -c -classpath Vexon-1.0.0-Mobile-Fix.jar \
  com.vexon.util.render.CustomFontRenderer | grep HeadlessFontMetrics
sha256sum Vexon-1.0.0-Mobile-Fix.jar
```

For a runtime smoke test you need the Minecraft/Fabric classpath; the release
was checked with JVM `-Xverify:all` and a stubbed headless harness.
