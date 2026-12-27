package com.gregtechceu.gtceu.uipro.render;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.Objects;

@OnlyIn(Dist.CLIENT)
public final class FittedText {

    private Component component = Component.empty();
    private String plain = "";
    private int plainGeneration = -1;
    private boolean stripped;
    private String source = "";
    private int maxWidth = -1;
    private int generation = -1;
    private String fitted = "";
    private int width;

    public String fit(String text, int maxWidth) {
        if (maxWidth != this.maxWidth || generation != UIText.generation() || !text.equals(source)) {
            source = text;
            this.maxWidth = maxWidth;
            generation = UIText.generation();
            fitted = UIText.fit(text, maxWidth);
            width = UIText.width(fitted);
        }
        return fitted;
    }

    public String fit(Component text, int maxWidth) {
        return fit(text, maxWidth, false);
    }

    public String fitPlain(Component text, int maxWidth) {
        return fit(text, maxWidth, true);
    }

    private String fit(Component text, int maxWidth, boolean stripFormatting) {
        if (text != component || plainGeneration != UIText.generation() || stripped != stripFormatting) {
            component = text;
            String raw = text.getString();
            plain = stripFormatting ? Objects.requireNonNullElse(ChatFormatting.stripFormatting(raw), "") : raw;
            plainGeneration = UIText.generation();
            stripped = stripFormatting;
        }
        return fit(plain, maxWidth);
    }

    public int width() {
        return width;
    }

    public boolean isTruncated() {
        return fitted != source;
    }
}
