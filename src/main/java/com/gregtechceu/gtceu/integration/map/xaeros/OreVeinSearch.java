package com.gregtechceu.gtceu.integration.map.xaeros;

import java.util.Locale;

public final class OreVeinSearch {

    private OreVeinSearch() {}

    public static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    public static boolean matches(String searchableText, String normalizedTerm) {
        return normalizedTerm.isEmpty() || searchableText.contains(normalizedTerm);
    }
}
