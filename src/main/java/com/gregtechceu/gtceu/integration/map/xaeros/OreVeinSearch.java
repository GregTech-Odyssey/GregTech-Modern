package com.gregtechceu.gtceu.integration.map.xaeros;

import com.ibm.icu.text.Transliterator;

import java.util.Locale;

public final class OreVeinSearch {

    private static final ThreadLocal<Transliterator> PINYIN = ThreadLocal.withInitial(
            () -> Transliterator.getInstance("Han-Latin; Latin-ASCII"));

    private OreVeinSearch() {}

    public static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    public static String index(String value) {
        String normalized = normalize(value);
        String pinyin = PINYIN.get().transliterate(normalized);
        var compactPinyin = new StringBuilder(pinyin.length());
        var initials = new StringBuilder();
        boolean inSyllable = false;
        for (int i = 0; i < pinyin.length(); i++) {
            char character = pinyin.charAt(i);
            if (Character.isLetterOrDigit(character)) {
                compactPinyin.append(character);
                if (!inSyllable) initials.append(character);
                inSyllable = true;
            } else {
                inSyllable = false;
            }
        }
        return new StringBuilder(normalized.length() + pinyin.length() + compactPinyin.length() + initials.length() + 3)
                .append(normalized).append(' ')
                .append(pinyin).append(' ')
                .append(compactPinyin).append(' ')
                .append(initials)
                .toString();
    }

    public static boolean matches(String searchableText, String normalizedTerm) {
        return normalizedTerm.isEmpty() || searchableText.contains(normalizedTerm);
    }
}
