package ru.method.crystallvisual.utils.render.fonts;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.class_1011;
import net.minecraft.class_10142;
import net.minecraft.class_10156;
import net.minecraft.class_1043;
import net.minecraft.class_286;
import net.minecraft.class_287;
import net.minecraft.class_290;
import net.minecraft.class_293;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_4587;
import net.minecraft.class_9801;
import org.joml.Matrix4f;
import ru.method.crystallvisual.CrystallVisual;
import ru.method.crystallvisual.api.accessor.MinecraftClientAccess;

/**
 * Pitch Dark TTF font renderer.
 *
 * <p>Generates a packed antialiased glyph atlas at runtime from a system TrueType font
 * (Segoe UI -> Arial -> Dialog fallback), covering Latin and Cyrillic, and draws text with
 * immediate-mode quads through the current 1.21.4 render API (Tessellator / BufferBuilder /
 * RenderSystem).</p>
 */
public final class FontRenderer
implements MinecraftClientAccess {
    public enum Weight {
        REGULAR,
        BOLD
    }

    private static final int BASE_SIZE = 32;
    private static final int PADDING = 3;
    private static final int ATLAS_WIDTH = 1024;

    public static final FontRenderer REGULAR = new FontRenderer(Weight.REGULAR);
    public static final FontRenderer BOLD = new FontRenderer(Weight.BOLD);

    private final Weight weight;
    private volatile GlyphData data;
    private volatile class_1043 texture;
    private class_2960 identifier;

    private FontRenderer(Weight weight) {
        this.weight = weight;
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    public static FontRenderer of(Weight weight) {
        return weight == Weight.BOLD ? BOLD : REGULAR;
    }

    public float draw(class_4587 matrices, String text, float x, float y, float size, Color color) {
        if (text == null || text.isEmpty() || color == null || color.getAlpha() <= 0 || size <= 0.0f) {
            return x;
        }
        GlyphData d = ensureGlyphs();
        ensureTexture(d);
        class_1043 tex = this.texture;
        if (tex == null) {
            return x;
        }
        float scale = size / (float)BASE_SIZE;
        Matrix4f matrix = matrices.method_23760().method_23761();
        int argb = color.getRGB();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader((class_10156)class_10142.field_53880);
        RenderSystem.setShaderTexture(0, this.identifier);
        class_287 buffer = RenderSystem.renderThreadTesselator().method_60827(class_293.class_5596.field_27382, class_290.field_1575);
        float penX = x;
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            Glyph glyph = d.glyphs.getOrDefault(cp, d.fallback);
            float gx = penX;
            float gy = y;
            float gw = d.cellW * scale;
            float gh = d.cellH * scale;
            buffer.method_22918(matrix, gx, gy, 0.0f).method_22913(glyph.u0, glyph.v0).method_39415(argb);
            buffer.method_22918(matrix, gx, gy + gh, 0.0f).method_22913(glyph.u0, glyph.v1).method_39415(argb);
            buffer.method_22918(matrix, gx + gw, gy + gh, 0.0f).method_22913(glyph.u1, glyph.v1).method_39415(argb);
            buffer.method_22918(matrix, gx + gw, gy, 0.0f).method_22913(glyph.u1, glyph.v0).method_39415(argb);
            penX += glyph.advance * scale;
        }
        class_286.method_43433((class_9801)buffer.method_60800());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        return penX;
    }

    public float width(String text, float size) {
        if (text == null || text.isEmpty()) {
            return 0.0f;
        }
        GlyphData d = ensureGlyphs();
        float scale = size / (float)BASE_SIZE;
        float total = 0.0f;
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            Glyph glyph = d.glyphs.getOrDefault(cp, d.fallback);
            total += glyph.advance * scale;
        }
        return total;
    }

    public float height(float size) {
        GlyphData d = ensureGlyphs();
        return d.cellH * (size / (float)BASE_SIZE);
    }

    public String fitText(String text, float size, float maxWidth) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (width(text, size) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        float ell = width(ellipsis, size);
        float budget = Math.max(0.0f, maxWidth - ell);
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            String s = new String(Character.toChars(cp));
            if (width(sb.toString() + s, size) > budget) {
                break;
            }
            sb.append(s);
            i += Character.charCount(cp);
        }
        return sb + ellipsis;
    }

    // ------------------------------------------------------------------
    // Atlas generation (pure AWT, thread-safe)
    // ------------------------------------------------------------------

    private GlyphData ensureGlyphs() {
        GlyphData d = this.data;
        if (d != null) {
            return d;
        }
        synchronized (this) {
            d = this.data;
            if (d == null) {
                d = generate();
                this.data = d;
            }
            return d;
        }
    }

    private GlyphData generate() {
        java.awt.Font awt = resolveAwtFont();
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        FontRenderContext frc;
        FontMetrics fm;
        try {
            pg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            pg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            frc = pg.getFontRenderContext();
            fm = pg.getFontMetrics(awt);
        }
        finally {
            pg.dispose();
        }
        int ascent = Math.max(1, fm.getAscent());
        int descent = Math.max(0, fm.getDescent());
        int cellW = Math.max(16, fm.getMaxAdvance()) + PADDING * 2;
        int cellH = ascent + descent + PADDING * 2;

        Set<Integer> codePoints = buildCodePoints();
        int cols = Math.max(1, ATLAS_WIDTH / cellW);
        int rows = (codePoints.size() + cols - 1) / cols;
        int atlasHeight = nextPow2(rows * cellH);

        BufferedImage atlas = new BufferedImage(ATLAS_WIDTH, atlasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ag = atlas.createGraphics();
        Map<Integer, Glyph> glyphs = new HashMap<Integer, Glyph>(codePoints.size() * 2);
        Glyph fallback = null;
        try {
            ag.setColor(Color.WHITE);
            ag.setFont(awt);
            ag.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            ag.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            ag.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            int idx = 0;
            for (int cp : codePoints) {
                String s = new String(Character.toChars(cp));
                GlyphVector gv = awt.createGlyphVector(frc, s);
                float advance = gv.getGlyphMetrics(0).getAdvanceX();
                int col = idx % cols;
                int row = idx / cols;
                int px = col * cellW;
                int py = row * cellH;
                ag.drawGlyphVector(gv, px + PADDING, py + PADDING + ascent);
                float u0 = (float)px / (float)ATLAS_WIDTH;
                float u1 = (float)(px + cellW) / (float)ATLAS_WIDTH;
                float v0 = 1.0f - (float)py / (float)atlasHeight;
                float v1 = 1.0f - (float)(py + cellH) / (float)atlasHeight;
                Glyph glyph = new Glyph(advance, u0, v0, u1, v1);
                glyphs.put(cp, glyph);
                if (cp == '?') {
                    fallback = glyph;
                }
                idx++;
            }
        }
        finally {
            ag.dispose();
        }
        if (fallback == null) {
            fallback = glyphs.values().iterator().next();
        }
        return new GlyphData(atlas, ATLAS_WIDTH, atlasHeight, cellW, cellH, glyphs, fallback);
    }

    private java.awt.Font resolveAwtFont() {
        int style = this.weight == Weight.BOLD ? java.awt.Font.BOLD : java.awt.Font.PLAIN;
        String[] preferred = {"Segoe UI", "Arial", "Tahoma", "Verdana", "Dialog"};
        for (String name : preferred) {
            java.awt.Font font = new java.awt.Font(name, style, BASE_SIZE);
            if (font.canDisplay('\u0410') && font.canDisplay('\u044f') && font.canDisplay('\u0401') && font.canDisplay('\u0451') && font.canDisplay('A')) {
                return font;
            }
        }
        return new java.awt.Font(java.awt.Font.DIALOG, style, BASE_SIZE);
    }

    private static Set<Integer> buildCodePoints() {
        Set<Integer> set = new LinkedHashSet<Integer>();
        // Basic Latin (printable).
        for (int c = 32; c <= 126; c++) {
            set.add(c);
        }
        // Latin-1 supplement (includes «, », °, ±, ×, Ñ, etc.).
        for (int c = 0xA0; c <= 0xFF; c++) {
            set.add(c);
        }
        // Cyrillic + Cyrillic supplement (RU + UA: Ё, Є, Ї, etc.).
        for (int c = 0x0400; c <= 0x045F; c++) {
            set.add(c);
        }
        // General punctuation / dashes / quotes / ellipsis.
        for (int c = 0x2010; c <= 0x2030; c++) {
            set.add(c);
        }
        // A few common extras.
        set.add(0x20BD); // ₽
        set.add(0x2116); // №
        set.add(0x2192); // →
        set.add(0x221E); // ∞
        set.add(0x2713); // ✓
        set.add(0x2715); // ✕
        set.add(0x2717); // ✗
        set.add(0x00B0); // ° (already in Latin-1, kept explicit)
        return set;
    }

    private static int nextPow2(int n) {
        int v = 1;
        while (v < n) {
            v <<= 1;
        }
        return v;
    }

    // ------------------------------------------------------------------
    // Texture upload (render thread)
    // ------------------------------------------------------------------

    private void ensureTexture(GlyphData d) {
        if (this.texture != null) {
            return;
        }
        synchronized (this) {
            if (this.texture != null) {
                return;
            }
            try {
                int w = d.image.getWidth();
                int h = d.image.getHeight();
                class_1011 img = null;
                class_1043 tex = null;
                try {
                    img = new class_1011(w, h, false);
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            img.method_61941(x, y, d.image.getRGB(x, y));
                        }
                    }
                    tex = new class_1043(img);
                    img = null;
                    tex.method_4527(true, false);
                    this.identifier = CrystallVisual.id("fonts/pitchdark_" + (this.weight == Weight.BOLD ? "bold" : "regular"));
                    class_310.method_1551().method_1531().method_4616(this.identifier, tex);
                    this.texture = tex;
                }
                finally {
                    if (img != null) {
                        img.close();
                    }
                }
            }
            catch (Throwable throwable) {
                this.texture = null;
            }
        }
    }

    // ------------------------------------------------------------------
    // Types
    // ------------------------------------------------------------------

    private static final class GlyphData {
        final BufferedImage image;
        final int atlasW;
        final int atlasH;
        final int cellW;
        final int cellH;
        final Map<Integer, Glyph> glyphs;
        final Glyph fallback;

        GlyphData(BufferedImage image, int atlasW, int atlasH, int cellW, int cellH, Map<Integer, Glyph> glyphs, Glyph fallback) {
            this.image = image;
            this.atlasW = atlasW;
            this.atlasH = atlasH;
            this.cellW = cellW;
            this.cellH = cellH;
            this.glyphs = glyphs;
            this.fallback = fallback;
        }
    }

    private static final class Glyph {
        final float advance;
        final float u0;
        final float v0;
        final float u1;
        final float v1;

        Glyph(float advance, float u0, float v0, float u1, float v1) {
            this.advance = advance;
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
        }
    }
}
