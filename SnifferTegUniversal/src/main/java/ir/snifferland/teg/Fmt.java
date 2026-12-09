package ir.snifferland.teg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Fmt {
    private Fmt() {
    }

    /** '&' and '§' colour codes to a Component (not italic). */
    public static Component text(String s) {
        return LegacyComponentSerializer.legacySection()
                .deserialize(s.replace('&', '§'))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** 9999999 -> "9.9m", 100000 -> "100k", 1000000 -> "1m", 57 -> "57". Rounds down. */
    public static String compact(long n) {
        if (n >= 1_000_000_000L) return trim(n / 1_000_000_000.0, "b");
        if (n >= 1_000_000L) return trim(n / 1_000_000.0, "m");
        if (n >= 1_000L) return trim(n / 1_000.0, "k");
        return Long.toString(n);
    }

    private static String trim(double v, String suffix) {
        double floored = Math.floor(v * 10.0) / 10.0;
        String s = String.format(Locale.US, "%.1f", floored);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s + suffix;
    }

    public static String full(long n) {
        return String.format(Locale.US, "%,d", n);
    }

    /** Parses 999999, 1,000, 5k, 2.5m, 1b. Returns -1 when invalid. */
    public static long parse(String in) {
        if (in == null) return -1;
        String s = in.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "");
        if (s.isEmpty()) return -1;
        double mul = 1;
        char last = s.charAt(s.length() - 1);
        if (last == 'k') mul = 1_000d;
        else if (last == 'm') mul = 1_000_000d;
        else if (last == 'b') mul = 1_000_000_000d;
        if (mul != 1) s = s.substring(0, s.length() - 1);
        try {
            double v = Double.parseDouble(s) * mul;
            if (Double.isNaN(v) || Double.isInfinite(v) || v < 1 || v > TegStore.MAX) return -1;
            return (long) v;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static ItemStack item(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(text(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(text(s));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    public static String fill(String template, Object... kv) {
        String s = template;
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", String.valueOf(kv[i + 1]));
        return s;
    }

    public static Material material(Object o, Material def) {
        if (o == null) return def;
        Material m = Material.matchMaterial(String.valueOf(o));
        return m == null ? def : m;
    }

    public static long num(Map<?, ?> m, String key, long def) {
        Object o = m.get(key);
        return o instanceof Number ? ((Number) o).longValue() : def;
    }
}
