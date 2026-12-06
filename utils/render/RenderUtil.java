package ru.method.crystallvisual.utils.render;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.class_10142;
import net.minecraft.class_10156;
import net.minecraft.class_286;
import net.minecraft.class_287;
import net.minecraft.class_290;
import net.minecraft.class_293;
import net.minecraft.class_332;
import net.minecraft.class_4587;
import net.minecraft.class_9801;
import org.joml.Matrix4f;
import ru.method.crystallvisual.screen.clickgui.PitchDarkTheme;

/**
 * Pitch Dark 2D render primitives for Minecraft 1.21.4.
 *
 * <p>Self-contained immediate-mode helpers built on the current render API
 * (RenderSystem / Tessellator / BufferBuilder / BufferRenderer) with no deprecated calls.</p>
 */
public final class RenderUtil {
    private static final int ARC_SEGMENTS = 12;

    private RenderUtil() {
        throw new UnsupportedOperationException("Utility class");
    }

    // ------------------------------------------------------------------
    // Rounded rectangles
    // ------------------------------------------------------------------

    public static void roundedRect(class_4587 matrices, float x, float y, float w, float h, float radius, Color color) {
        if (matrices == null || color == null || color.getAlpha() <= 0 || w <= 0.0f || h <= 0.0f) {
            return;
        }
        float r = clampRadius(radius, w, h);
        Matrix4f matrix = matrices.method_23760().method_23761();
        int argb = color.getRGB();
        List<float[]> perimeter = perimeter(x, y, w, h, r);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        class_287 buffer = RenderSystem.renderThreadTesselator().method_60827(class_293.class_5596.field_27381, class_290.field_1576);
        buffer.method_22918(matrix, x + w / 2.0f, y + h / 2.0f, 0.0f).method_39415(argb);
        for (float[] p : perimeter) {
            buffer.method_22918(matrix, p[0], p[1], 0.0f).method_39415(argb);
        }
        float[] first = perimeter.get(0);
        buffer.method_22918(matrix, first[0], first[1], 0.0f).method_39415(argb);
        RenderSystem.setShader((class_10156)class_10142.field_53876);
        class_286.method_43433((class_9801)buffer.method_60800());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void roundedRectH(class_4587 matrices, float x, float y, float w, float h, float radius, Color left, Color right) {
        if (matrices == null || w <= 0.0f || h <= 0.0f) {
            return;
        }
        float r = clampRadius(radius, w, h);
        Matrix4f matrix = matrices.method_23760().method_23761();
        List<float[]> perimeter = perimeter(x, y, w, h, r);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        class_287 buffer = RenderSystem.renderThreadTesselator().method_60827(class_293.class_5596.field_27381, class_290.field_1576);
        buffer.method_22918(matrix, x + w / 2.0f, y + h / 2.0f, 0.0f).method_39415(mix(left, right, 0.5f).getRGB());
        for (float[] p : perimeter) {
            float t = (p[0] - x) / w;
            buffer.method_22918(matrix, p[0], p[1], 0.0f).method_39415(mix(left, right, t).getRGB());
        }
        float[] first = perimeter.get(0);
        buffer.method_22918(matrix, first[0], first[1], 0.0f).method_39415(mix(left, right, (first[0] - x) / w).getRGB());
        RenderSystem.setShader((class_10156)class_10142.field_53876);
        class_286.method_43433((class_9801)buffer.method_60800());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void roundedRectV(class_4587 matrices, float x, float y, float w, float h, float radius, Color top, Color bottom) {
        if (matrices == null || w <= 0.0f || h <= 0.0f) {
            return;
        }
        float r = clampRadius(radius, w, h);
        Matrix4f matrix = matrices.method_23760().method_23761();
        List<float[]> perimeter = perimeter(x, y, w, h, r);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        class_287 buffer = RenderSystem.renderThreadTesselator().method_60827(class_293.class_5596.field_27381, class_290.field_1576);
        buffer.method_22918(matrix, x + w / 2.0f, y + h / 2.0f, 0.0f).method_39415(mix(top, bottom, 0.5f).getRGB());
        for (float[] p : perimeter) {
            float t = (p[1] - y) / h;
            buffer.method_22918(matrix, p[0], p[1], 0.0f).method_39415(mix(top, bottom, t).getRGB());
        }
        float[] first = perimeter.get(0);
        buffer.method_22918(matrix, first[0], first[1], 0.0f).method_39415(mix(top, bottom, (first[1] - y) / h).getRGB());
        RenderSystem.setShader((class_10156)class_10142.field_53876);
        class_286.method_43433((class_9801)buffer.method_60800());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void outline(class_4587 matrices, float x, float y, float w, float h, float radius, float thickness, Color color) {
        if (matrices == null || color == null || color.getAlpha() <= 0 || w <= 0.0f || h <= 0.0f || thickness <= 0.0f) {
            return;
        }
        float r = clampRadius(radius, w, h);
        float t = Math.min(thickness, Math.min(w, h) * 0.5f);
        List<float[]> outer = perimeter(x, y, w, h, r);
        List<float[]> inner = perimeter(x + t, y + t, w - t * 2.0f, h - t * 2.0f, Math.max(0.0f, r - t));
        Matrix4f matrix = matrices.method_23760().method_23761();
        int argb = color.getRGB();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        class_287 buffer = RenderSystem.renderThreadTesselator().method_60827(class_293.class_5596.field_27380, class_290.field_1576);
        int n = outer.size();
        for (int i = 0; i < n; i++) {
            float[] o = outer.get(i);
            float[] in = inner.get(i);
            buffer.method_22918(matrix, o[0], o[1], 0.0f).method_39415(argb);
            buffer.method_22918(matrix, in[0], in[1], 0.0f).method_39415(argb);
        }
        float[] o0 = outer.get(0);
        float[] i0 = inner.get(0);
        buffer.method_22918(matrix, o0[0], o0[1], 0.0f).method_39415(argb);
        buffer.method_22918(matrix, i0[0], i0[1], 0.0f).method_39415(argb);
        RenderSystem.setShader((class_10156)class_10142.field_53876);
        class_286.method_43433((class_9801)buffer.method_60800());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void glow(class_4587 matrices, float x, float y, float w, float h, float radius, Color color, float spread) {
        if (matrices == null || color == null || spread <= 0.0f) {
            return;
        }
        int a = color.getAlpha();
        roundedRect(matrices, x - spread, y - spread, w + spread * 2.0f, h + spread * 2.0f, radius + spread, withAlpha(color, (int)(a * 0.22f)));
        roundedRect(matrices, x - spread * 0.5f, y - spread * 0.5f, w + spread, h + spread, radius + spread * 0.5f, withAlpha(color, (int)(a * 0.45f)));
    }

    // ------------------------------------------------------------------
    // Small composable widgets
    // ------------------------------------------------------------------

    public static void drawSwitch(class_4587 matrices, float x, float y, float w, float h, float progress, boolean on) {
        float r = h * 0.5f;
        Color track = on ? PitchDarkTheme.accent((float)Math.min(1.0, Math.max(0.0, progress))) : PitchDarkTheme.HOVER;
        roundedRect(matrices, x, y, w, h, r, track);
        float knob = h - 3.0f;
        float inset = 1.5f;
        float knobX = x + inset + (w - inset * 2.0f - knob) * progress;
        roundedRect(matrices, knobX, y + (h - knob) * 0.5f, knob, knob, knob * 0.5f, PitchDarkTheme.TEXT_ACTIVE);
    }

    // ------------------------------------------------------------------
    // Scissor (DrawContext based)
    // ------------------------------------------------------------------

    public static void startScissor(class_332 context, float x, float y, float w, float h) {
        if (context == null) {
            return;
        }
        context.method_44379((int)Math.floor(x), (int)Math.floor(y), (int)Math.ceil(x + w), (int)Math.ceil(y + h));
    }

    public static void stopScissor(class_332 context) {
        if (context == null) {
            return;
        }
        try {
            context.method_44380();
        }
        catch (IllegalStateException ignored) {
        }
    }

    public static void scissored(class_332 context, float x, float y, float w, float h, Runnable body) {
        startScissor(context, x, y, w, h);
        try {
            body.run();
        }
        finally {
            stopScissor(context);
        }
    }

    // ------------------------------------------------------------------
    // Color helpers
    // ------------------------------------------------------------------

    public static Color mix(Color a, Color b, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        return new Color(
            (int)(a.getRed() + (b.getRed() - a.getRed()) * t),
            (int)(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
            (int)(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
            (int)(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t)
        );
    }

    public static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    // ------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------

    private static float clampRadius(float radius, float w, float h) {
        return Math.max(0.0f, Math.min(radius, Math.min(w, h) * 0.5f));
    }

    private static List<float[]> perimeter(float x, float y, float w, float h, float r) {
        List<float[]> pts = new ArrayList<float[]>(ARC_SEGMENTS * 4 + 8);
        // Top-left arc (pi -> 3pi/2).
        arc(pts, x + r, y + r, r, Math.PI, Math.PI * 1.5);
        // Top edge.
        pts.add(new float[]{x + r, y});
        pts.add(new float[]{x + w - r, y});
        // Top-right arc (3pi/2 -> 2pi).
        arc(pts, x + w - r, y + r, r, Math.PI * 1.5, Math.PI * 2.0);
        // Right edge.
        pts.add(new float[]{x + w, y + r});
        pts.add(new float[]{x + w, y + h - r});
        // Bottom-right arc (0 -> pi/2).
        arc(pts, x + w - r, y + h - r, r, 0.0, Math.PI * 0.5);
        // Bottom edge.
        pts.add(new float[]{x + w - r, y + h});
        pts.add(new float[]{x + r, y + h});
        // Bottom-left arc (pi/2 -> pi).
        arc(pts, x + r, y + h - r, r, Math.PI * 0.5, Math.PI);
        // Left edge.
        pts.add(new float[]{x, y + h - r});
        pts.add(new float[]{x, y + r});
        return pts;
    }

    private static void arc(List<float[]> pts, float cx, float cy, float r, float a0, float a1) {
        int steps = Math.max(2, ARC_SEGMENTS);
        for (int i = 0; i <= steps; i++) {
            float a = a0 + (a1 - a0) * ((float)i / (float)steps);
            pts.add(new float[]{cx + (float)Math.cos(a) * r, cy + (float)Math.sin(a) * r});
        }
    }
}
