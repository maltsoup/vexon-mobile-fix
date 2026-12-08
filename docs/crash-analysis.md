# Crash analysis: keybind selection on Vexon 1.0.0

## Symptom

Opening the ClickGUI, expanding a module, clicking **Bind: ...**, and pressing a
key crashes the client while the GUI renders the new label. The crash report
ends with:

```text
Description: Rendering screen
java.awt.HeadlessException
    at java.desktop/sun.java2d.HeadlessGraphicsEnvironment.getDefaultScreenDevice(HeadlessGraphicsEnvironment.java:58)
    at java.desktop/sun.font.FontDesignMetrics.getDefaultFrc(FontDesignMetrics.java:157)
    at java.desktop/sun.font.FontDesignMetrics.getMetrics(FontDesignMetrics.java:274)
    at java.desktop/java.awt.Font.getStringBounds(Font.java:2641)
    at java.desktop/java.awt.Font.getStringBounds(Font.java:2549)
    at knot//com.vexon.util.render.CustomFontRenderer.loadGlyph(CustomFontRenderer.java:85)
    at java.base/java.util.HashMap.computeIfAbsent(HashMap.java:1228)
    at knot//com.vexon.util.render.CustomFontRenderer.drawString(CustomFontRenderer.java:135)
    at knot//com.vexon.gui.ClickGUI.method_25394(ClickGUI.java:366)
```

The report's mod list contains `vexon: Vexon 1.0.0` and does **not** contain
`anubisplus`. This is a Vexon crash, not an Anubis crash.

## Why it happens

Vexon's custom font renderer caches a rasterised texture per string. On a cache
miss it calls `loadGlyph()`, which originally did:

```java
Graphics2D measureGraphics = new BufferedImage(1, 1, 2).createGraphics();
measureGraphics.setFont(this.font);
FontRenderContext fontContext = measureGraphics.getFontRenderContext();
Rectangle2D bounds = this.font.getStringBounds(text, fontContext);
```

`Font.getStringBounds(...)` reaches `FontDesignMetrics.getMetrics(font, frc)`.
That method compares the supplied `FontRenderContext` with the JVM's default
FRC by calling `getDefaultFrc()`. On a normal desktop the default FRC comes from
the default screen device. On this Android/Pojav runtime, `isHeadless()` is
false while the actual environment is a `HeadlessGraphicsEnvironment`, so
`getDefaultScreenDevice()` throws `HeadlessException`.

The GUI does not crash when it first opens because its existing labels have
already been cached. The label `Bind: ...` is new, so it triggers a cache miss
at exactly the wrong moment.

## Why the obvious workarounds are not enough

- **Passing a non-null `FontRenderContext`** does not help: `getMetrics` still
  calls `getDefaultFrc()` to compare against it.
- **Setting `java.awt.headless=true` at runtime** is unreliable. `GraphicsEnvironment`
  may already be initialised by Fabric/Minecraft/AWT, and changing a global AWT
  property can affect other mods.
- **Catching the exception and returning** avoids the crash but makes the
  keybind label disappear.

## The patch

`HeadlessFontMetrics` builds its own `FontRenderContext` directly:

```java
private static final FontRenderContext SAFE_FRC =
        new FontRenderContext(null, true, true);
```

It never asks for a screen device. Text bounds come from a `GlyphVector`:

```java
font.createGlyphVector(SAFE_FRC, text).getLogicalBounds()
```

Glyph textures are rasterised from the same vector's outline:

```java
graphics.fill(glyphVector.getOutline(x, y));
```

`CustomFontRenderer` is rewired to call this helper for measurement, width, and
drawing. The glyph-cache lookup is also wrapped: if `loadGlyph()` throws for any
reason, the cache returns `null` and `drawString` calls `drawFallback(...)`,
which uses Minecraft's own `TextRenderer` through reflection.

## Scope

Only `CustomFontRenderer.class` is rewritten. The helper class is added. The
manifest gets one marker attribute. All other jar entries, including modules,
mixins, assets, and nested libraries, are unchanged.

## Limits

- The fix was verified with JVM class verification and a headless stubbed
  harness, not on a physical Android device.
- If a future Vexon build changes the intermediary names used by the reflection
  fallback, the fallback becomes a no-op; the primary glyph-vector path does not
  depend on those names.
- Text rasterised from outlines can differ by a pixel or two from AWT's hinted
  text. Font size, colour, spacing, and layout are unchanged.
