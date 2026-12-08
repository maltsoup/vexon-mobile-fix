package com.vexon.util.render;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.function.Function;

/**
 * Headless-safe replacement for the AWT font-metrics calls used by Vexon's
 * CustomFontRenderer.
 *
 * <p>On Android/PojavLauncher, {@code java.awt.headless} can be false while the
 * actual GraphicsEnvironment is a {@code HeadlessGraphicsEnvironment}. In that
 * state {@code Font.getStringBounds(...)} and {@code Graphics2D.getFontMetrics()}
 * eventually call {@code FontDesignMetrics.getDefaultFrc()}, which tries to
 * obtain the default screen device and throws {@code HeadlessException}.</p>
 *
 * <p>This class never asks AWT for a screen device. It builds a
 * {@link FontRenderContext} directly and uses {@link GlyphVector} for both
 * measurement and rasterisation. If glyph generation still fails, the caller
 * falls back to Minecraft's built-in text renderer.</p>
 */
public final class HeadlessFontMetrics extends FontMetrics {

    private static final FontRenderContext SAFE_FRC =
            new FontRenderContext(null, true, true);

    private final Font font;

    private HeadlessFontMetrics(Font font) {
        super(font);
        this.font = font;
    }

    /** Replaces {@code Graphics2D.getFontMetrics()}. */
    public static FontMetrics getFontMetrics(Graphics2D graphics) {
        return new HeadlessFontMetrics(graphics.getFont());
    }

    /** Replaces {@code Font.getStringBounds(String, FontRenderContext)}. */
    public static Rectangle2D getStringBounds(Font font, String text,
                                              FontRenderContext ignored) {
        return glyphVector(font, text).getLogicalBounds();
    }

    public static int getStringWidth(Font font, String text) {
        return (int) Math.ceil(getStringBounds(font, text, null).getWidth());
    }

    /** Replaces {@code Graphics2D.drawString(String, int, int)}. */
    public static void drawString(Graphics2D graphics, String text, int x, int y) {
        Font font = graphics.getFont();
        graphics.fill(glyphVector(font, text).getOutline(x, y));
    }

    /**
     * Calls the original loader but turns any AWT/font failure into a cache
     * miss. The caller then renders the string with Minecraft's font.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object computeIfAbsent(Map map, String key, Function loader) {
        try {
            return map.computeIfAbsent(key, value -> {
                try {
                    return loader.apply(value);
                } catch (Throwable ignored) {
                    return null;
                }
            });
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Last-resort renderer that needs no AWT font machinery. Reflection keeps
     * this helper independent of Minecraft/Fabric mapping classes at compile
     * time; it is only used when glyph generation fails.
     */
    public static void drawFallback(Object context, String text,
                                    float x, float y, int color) {
        try {
            Class<?> clientClass = Class.forName("net.minecraft.class_310");
            Object client = clientClass.getMethod("method_1551").invoke(null);
            if (client == null) {
                return;
            }
            Object textRenderer = clientClass.getField("field_1772").get(client);
            if (textRenderer == null) {
                return;
            }
            Class<?> textRendererClass = Class.forName("net.minecraft.class_327");
            Class<?> contextClass = Class.forName("net.minecraft.class_332");
            contextClass.getMethod("method_51433",
                            textRendererClass, String.class,
                            int.class, int.class, int.class, boolean.class)
                    .invoke(context, textRenderer, (int) x, (int) y, color, false);
        } catch (Throwable ignored) {
            // The fallback is best-effort; never let it crash the render thread.
        }
    }

    private static GlyphVector glyphVector(Font font, String text) {
        return font.createGlyphVector(SAFE_FRC, text == null ? "" : text);
    }

    @Override
    public int stringWidth(String text) {
        return text == null ? 0 : getStringWidth(font, text);
    }

    @Override
    public int charWidth(int codePoint) {
        return getStringWidth(font, new String(Character.toChars(codePoint)));
    }

    @Override
    public int charWidth(char ch) {
        return getStringWidth(font, String.valueOf(ch));
    }

    @Override
    public int charsWidth(char[] data, int offset, int length) {
        return getStringWidth(font, new String(data, offset, length));
    }

    @Override
    public int bytesWidth(byte[] data, int offset, int length) {
        return getStringWidth(font, new String(data, offset, length));
    }

    @Override
    public int getAscent() {
        return (int) Math.ceil(font.getSize() * 0.8);
    }

    @Override
    public int getDescent() {
        return (int) Math.ceil(font.getSize() * 0.2);
    }

    @Override
    public int getLeading() {
        return 0;
    }

    @Override
    public int getMaxAdvance() {
        return -1;
    }

    @Override
    public int[] getWidths() {
        int[] widths = new int[256];
        for (int i = 0; i < widths.length; i++) {
            widths[i] = charWidth((char) i);
        }
        return widths;
    }
}
