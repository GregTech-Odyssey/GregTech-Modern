package com.gregtechceu.gtceu.api.machine.multiblockpro.composition;

import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;

public final class StructureParameterKey {

    private final String translationKey;
    @Nullable
    private final String descriptionKey;

    private StructureParameterKey(String translationKey, @Nullable String descriptionKey) {
        this.translationKey = translationKey;
        this.descriptionKey = descriptionKey;
    }

    public static StructureParameterKey of(String translationKey) {
        return new StructureParameterKey(translationKey, null);
    }

    public static StructureParameterKey of(String translationKey, String descriptionKey) {
        return new StructureParameterKey(translationKey, descriptionKey);
    }

    public String getTranslationKey() {
        return translationKey;
    }

    @Nullable
    public String getDescriptionKey() {
        return descriptionKey;
    }

    public Component getName() {
        return Component.translatable(translationKey);
    }

    @Override
    public String toString() {
        return translationKey;
    }
}
