package pl.kiwihub;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Locale;

public final class Util {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();

    private Util() {}

    /** Tekst z kolorami &a, &f itd. */
    public static Component c(String s) {
        return LEGACY.deserialize(s);
    }

    /** To samo, ale bez domyślnej kursywy (do nazw i opisów przedmiotów). */
    public static Component ic(String s) {
        return c(s).decoration(TextDecoration.ITALIC, false);
    }

    private static String num(double d) {
        String s = String.format(Locale.US, "%.2f", d);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            s = s.replaceAll("\\.$", "");
        }
        return s;
    }

    /** 4300 -> $4.3k */
    public static String money(long v) {
        if (v >= 1_000_000_000L) return "$" + num(v / 1_000_000_000.0) + "b";
        if (v >= 1_000_000L) return "$" + num(v / 1_000_000.0) + "m";
        if (v >= 1_000L) return "$" + num(v / 1_000.0) + "k";
        return "$" + v;
    }

    /** Parsuje 1000, 2k, 1.5m, 3b. Zwraca -1 gdy błąd. */
    public static long parseAmount(String s) {
        try {
            s = s.toLowerCase(Locale.ROOT).replace(",", ".").trim();
            double mult = 1;
            if (s.endsWith("k")) { mult = 1_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { mult = 1_000_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("b")) { mult = 1_000_000_000; s = s.substring(0, s.length() - 1); }
            double v = Double.parseDouble(s) * mult;
            if (v < 0 || v > 1e15) return -1;
            return Math.round(v);
        } catch (Exception e) {
            return -1;
        }
    }
}
