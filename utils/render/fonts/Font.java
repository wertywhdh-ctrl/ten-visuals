package ru.method.crystallvisual.utils.render.fonts;

import ru.method.crystallvisual.api.render.msdf.MsdfFont;
import ru.method.crystallvisual.utils.render.fonts.Instance;

public record Font(MsdfFont font) {
    public Instance getFont(float f) {
        return new Instance(this.font, f);
    }

    public float getWidth(String string, float f) {
        return this.font.getWidth(string, f);
    }

    public float getHeight(float f) {
        return this.font.getHeight(f);
    }
}

