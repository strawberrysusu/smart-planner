package com.planner.common;

import java.text.Normalizer;

public final class Letters {

    private Letters() {
    }

    public static int count(String text) {
        return text.codePointCount(0, text.length());
    }

    public static boolean hasLetterOrDigit(String text) {
        return text.codePoints().anyMatch(c -> Character.isLetterOrDigit(c) && !isHangulFiller(c));
    }

    public static boolean hasVisible(String text) {
        return text.codePoints().anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c)
                && !isInvisibleType(Character.getType(c)) && !isHangulFiller(c) && c != 0x2800);
    }

    public static String clean(String text) {
        String composed = Normalizer.normalize(text, Normalizer.Form.NFC);
        StringBuilder kept = new StringBuilder();
        composed.codePoints()
                .filter(c -> Character.getType(c) != Character.FORMAT || c == 0x200D)
                .forEach(kept::appendCodePoint);
        return kept.toString().strip();
    }

    private static boolean isInvisibleType(int type) {
        return type == Character.FORMAT || type == Character.CONTROL || type == Character.NON_SPACING_MARK
                || type == Character.ENCLOSING_MARK || type == Character.UNASSIGNED || type == Character.SURROGATE;
    }

    private static boolean isHangulFiller(int codePoint) {
        return codePoint == 0x3164 || codePoint == 0x115F || codePoint == 0x1160 || codePoint == 0xFFA0;
    }

}
