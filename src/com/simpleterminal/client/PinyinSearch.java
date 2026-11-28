package com.simpleterminal.client;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Uses NotEnoughCharacters (NECH) when present; NECH already carries the full
 * pinyin/initial data used by GTNH's NEI search. Without NECH we fall back to a
 * normal case-insensitive substring match.
 */
public final class PinyinSearch {

    private static boolean lookedUp;
    private static Object api;
    private static Method contains;

    private PinyinSearch() {}

    public static boolean matches(String text, String query) {
        if (text == null || query == null) return false;
        String lowerText = text.toLowerCase(Locale.ROOT);
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        if (lowerText.contains(lowerQuery)) return true;

        if (!lookedUp) {
            lookedUp = true;
            try {
                Class<?> clazz = Class.forName("com.asdflj.nech.API");
                api = clazz.getField("INSTANCE")
                    .get(null);
                if (api != null) {
                    try {
                        contains = clazz.getMethod("contains", String.class, String.class);
                    } catch (NoSuchMethodException ignored) {
                        contains = clazz.getMethod("contains", CharSequence.class, CharSequence.class);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (api == null || contains == null) return false;
        try {
            Object result = contains.invoke(api, text, query);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
