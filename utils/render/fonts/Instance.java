package ru.method.crystallvisual.utils.render.fonts;

import ru.method.crystallvisual.api.render.msdf.MsdfFont;

public record Instance(MsdfFont font, float size) {
    public float getWidth(String string) {
        return this.font.getWidth(string, this.size);
    }

    public float getHeight() {
        return this.font.getHeight(this.size);
    }
}

