package com.gregtechceu.gtceu.integration.map.xaeros;

import com.ibm.icu.text.Transliterator;

import java.util.Locale;

public final class OreVeinSearch {

    private static final ThreadLocal<Transliterator> HAN_TO_LATIN = ThreadLocal.withInitial(
            () -> Transliterator.getInstance("Han-Latin"));
    private static final ThreadLocal<Transliterator> LATIN_TO_ASCII = ThreadLocal.withInitial(
            () -> Transliterator.getInstance("Latin-ASCII"));

    private OreVeinSearch() {}

    public static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    public static String index(String value) {
        String normalized = normalize(value);
        String rawPinyin = HAN_TO_LATIN.get().transliterate(normalized);
        Transliterator toAscii = LATIN_TO_ASCII.get();
        String pinyin = toAscii.transliterate(rawPinyin);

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

        var indexed = new StringBuilder(
                normalized.length() + pinyin.length() + compactPinyin.length() + initials.length() + 3)
                .append(normalized).append(' ')
                .append(pinyin).append(' ')
                .append(compactPinyin).append(' ')
                .append(initials);

        // 仅在拼音含 ü 音节时补充 v 变体，兼容中文输入习惯（如“铝”-> lv、“绿宝石”-> lvbaoshi）。
        String vSource = replaceUmlautU(rawPinyin);
        if (vSource != null) {
            String vPinyin = toAscii.transliterate(vSource);
            indexed.append(' ').append(vPinyin).append(' ');
            for (int i = 0; i < vPinyin.length(); i++) {
                char character = vPinyin.charAt(i);
                if (Character.isLetterOrDigit(character)) indexed.append(character);
            }
        }
        return indexed.toString();
    }

    private static String replaceUmlautU(String text) {
        StringBuilder replaced = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 'ü' || c == 'ǖ' || c == 'ǘ' || c == 'ǚ' || c == 'ǜ') {
                if (replaced == null) {
                    replaced = new StringBuilder(text.length());
                    replaced.append(text, 0, i);
                }
                replaced.append('v');
            } else if (replaced != null) {
                replaced.append(c);
            }
        }
        return replaced == null ? null : replaced.toString();
    }

    public static boolean matches(String searchableText, String normalizedTerm) {
        return normalizedTerm.isEmpty() || searchableText.contains(normalizedTerm);
    }
}
