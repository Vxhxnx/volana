package io.github.vxhxnx.volana;

import java.util.Locale;

/** Français ou anglais, au choix dans les réglages. */
final class L {
    static boolean en;

    private L() {}

    static String t(String fr, String english) { return en ? english : fr; }

    static Locale locale() { return en ? Locale.UK : Locale.FRANCE; }
}
