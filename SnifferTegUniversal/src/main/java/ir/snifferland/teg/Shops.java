package ir.snifferland.teg;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Rank shop, coin shop and the Teg voucher item. */
public final class Shops {
    private final TegPlugin plugin;
    private final NamespacedKey voucherKey;

    public Shops(TegPlugin plugin) {
        this.plugin = plugin;
        this.voucherKey = new NamespacedKey(plugin, "teg_voucher");
    }

    // ------------------------------------------------------------------ messages
    public String msg(String key, Object... kv) {
        String prefix = plugin.getConfig().getString("messages.prefix", "&8[&bTeg&8] &7");
        String m = plugin.getConfig().getString("messages." + key, key);
        return prefix + Fmt.fill(m, kv);
    }

    public void send(Player p, String key, Object... kv) {
        p.sendMessage(Fmt.text(msg(key, kv)));
    }

    private String cur() {
        return plugin.getConfig().getString("currency", "Teg");
    }

    // ------------------------------------------------------------------ voucher
    public ItemStack voucher(long amount) {
        ItemStack it = new ItemStack(Material.EMERALD);
        ItemMeta m = it.getItemMeta();
        m.displayName(Fmt.text("&a&l" + Fmt.compact(amount) + " " + cur()));
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        lore.add(Fmt.text("&7Value: &f" + Fmt.full(amount) + " " + cur()));
        lore.add(Fmt.text(""));
        lore.add(Fmt.text("&eRight click to redeem"));
        m.lore(lore);
        glint(m);
        m.getPersistentDataContainer().set(voucherKey, PersistentDataType.LONG, amount);
        it.setItemMeta(m);
        return it;
    }

    /** Glint: override on 1.20.5+, otherwise a hidden dummy enchantment. Everything by reflection (API changed a lot). */
    private static void glint(ItemMeta m) {
        try {
            Method g = ItemMeta.class.getMethod("setEnchantmentGlintOverride", Boolean.class);
            g.invoke(m, Boolean.TRUE);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Class<?> ec = Class.forName("org.bukkit.enchantments.Enchantment");
            Method byKey = ec.getMethod("getByKey", NamespacedKey.class);
            Object e = byKey.invoke(null, NamespacedKey.minecraft("luck_of_the_sea"));
            if (e == null) e = byKey.invoke(null, NamespacedKey.minecraft("unbreaking"));
            if (e == null) return;
            ItemMeta.class.getMethod("addEnchant", ec, int.class, boolean.class).invoke(m, e, 1, true);
            for (ItemFlag f : ItemFlag.values()) {
                if (f.name().equals("HIDE_ENCHANTS")) m.addItemFlags(f);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Value of a voucher, or -1 if the item is not one. */
    public long voucherValue(ItemStack it) {
        if (it == null || it.getType() != Material.EMERALD || !it.hasItemMeta()) return -1;
        Long v = it.getItemMeta().getPersistentDataContainer().get(voucherKey, PersistentDataType.LONG);
        return v == null ? -1 : v;
    }

    // ------------------------------------------------------------------ rank shop
    public void openRanks(Player p) {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("rank-shop");
        if (cfg == null) return;
        List<Map<?, ?>> durations = cfg.getMapList("durations");
        ConfigurationSection ranks = cfg.getConfigurationSection("ranks");
        if (ranks == null || durations.isEmpty()) return;

        Menu menu = new Menu(6, Fmt.text(cfg.getString("title", "&8Rank Shop")));
        ItemStack pane = Fmt.item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) menu.set(i, pane, null);

        long balance = plugin.store().get(p.getUniqueId());
        int d = 0;
        for (Map<?, ?> dur : durations) {
            if (d >= 2) break; // two rows of 3 lines fit in a 6 row menu
            final String label = String.valueOf(dur.get("label") != null ? dur.get("label") : "Rank");
            final long days = Fmt.num(dur, "days", 30);
            final long mult = Fmt.num(dur, "multiplier", 1);
            int baseRow = d * 3;

            menu.set(baseRow * 9 + 4, Fmt.item(Fmt.material(dur.get("header-material"), Material.CLOCK),
                    "&b&l" + label,
                    List.of("&7Your balance: &a" + Fmt.full(balance) + " " + cur())), null);

            int i = 0;
            for (String key : ranks.getKeys(false)) {
                ConfigurationSection r = ranks.getConfigurationSection(key);
                if (r == null || i >= 10) continue;
                final String name = r.getString("name", key);
                final String group = r.getString("group", key);
                final long price = r.getLong("price") * mult;
                int row = baseRow + 1 + i / 5;
                int col = 2 + i % 5;
                List<String> lore = new ArrayList<>();
                lore.add("&7Duration: &f" + label);
                lore.add("&7Price: &a" + Fmt.full(price) + " " + cur());
                lore.add("");
                lore.add("&eClick to buy");
                menu.set(row * 9 + col, Fmt.item(Fmt.material(r.getString("material"), Material.PAPER),
                        "&6&l" + name, lore), pl -> buyRank(pl, name, group, label, days, price));
                i++;
            }
            d++;
        }
        menu.open(p);
    }

    private void buyRank(Player p, String name, String group, String label, long days, long price) {
        TegStore st = plugin.store();
        if (!st.take(p.getUniqueId(), price)) {
            send(p, "not-enough", "price", Fmt.full(price), "balance", Fmt.full(st.get(p.getUniqueId())));
            return;
        }
        boolean ok = true;
        for (String c : plugin.getConfig().getStringList("rank-shop.commands")) {
            String cmd = Fmt.fill(c, "player", p.getName(), "group", group, "days", days, "rank", name);
            try {
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd)) ok = false;
            } catch (Throwable t) {
                ok = false;
            }
        }
        if (!ok) {
            st.add(p.getUniqueId(), price); // refund
            send(p, "purchase-failed");
            plugin.getLogger().warning("Rank purchase command failed for " + p.getName() + " (" + name + "); refunded.");
            return;
        }
        send(p, "rank-bought", "rank", name, "duration", label, "price", Fmt.full(price));
        openRanks(p); // refresh balance
    }

    // ------------------------------------------------------------------ coin shop
    public void openCoins(Player p) {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("coin-shop");
        if (cfg == null) return;
        List<Map<?, ?>> items = cfg.getMapList("items");
        Menu menu = new Menu(3, Fmt.text(cfg.getString("title", "&8Coin Shop")));
        ItemStack pane = Fmt.item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) menu.set(i, pane, null);

        long balance = plugin.store().get(p.getUniqueId());
        int n = Math.min(items.size(), 7);
        int start = 9 + (9 - n) / 2;
        for (int i = 0; i < n; i++) {
            Map<?, ?> m = items.get(i);
            final long amount = Fmt.num(m, "amount", 0);
            final long price = Fmt.num(m, "price", 0);
            if (amount <= 0 || price <= 0) continue;
            List<String> lore = new ArrayList<>();
            lore.add("&7Coins: &f" + Fmt.full(amount));
            lore.add("&7Price: &a" + Fmt.full(price) + " " + cur());
            lore.add("");
            lore.add("&7Your balance: &a" + Fmt.full(balance) + " " + cur());
            lore.add("&eClick to buy");
            menu.set(start + i, Fmt.item(Fmt.material(m.get("material"), Material.GOLD_INGOT),
                    "&6&l" + Fmt.compact(amount) + " Coins", lore), pl -> buyCoins(pl, amount, price));
        }
        menu.open(p);
    }

    private void buyCoins(Player p, long amount, long price) {
        TegStore st = plugin.store();
        if (!st.take(p.getUniqueId(), price)) {
            send(p, "not-enough", "price", Fmt.full(price), "balance", Fmt.full(st.get(p.getUniqueId())));
            return;
        }
        if (!deposit(p, amount)) {
            st.add(p.getUniqueId(), price); // refund
            send(p, "purchase-failed");
            plugin.getLogger().warning("Coin purchase failed for " + p.getName() + " (no Vault economy / fallback command); refunded.");
            return;
        }
        send(p, "coin-bought", "amount", Fmt.compact(amount), "price", Fmt.full(price));
        openCoins(p);
    }

    /** Gives normal server money through Vault (looked up by reflection) or a fallback console command. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean deposit(OfflinePlayer p, long amount) {
        try {
            Class<?> eco = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration((Class) eco);
            if (rsp != null) {
                Object provider = rsp.getProvider();
                Method dep = eco.getMethod("depositPlayer", OfflinePlayer.class, double.class);
                Object resp = dep.invoke(provider, p, (double) amount);
                Method ok = resp.getClass().getMethod("transactionSuccess");
                ok.setAccessible(true);
                return (Boolean) ok.invoke(resp);
            }
        } catch (ClassNotFoundException ignored) {
            // Vault not installed
        } catch (Throwable t) {
            plugin.getLogger().warning("Vault deposit failed: " + t);
        }
        String fb = plugin.getConfig().getString("coin-shop.fallback-command", "");
        if (fb != null && !fb.isBlank()) {
            try {
                return Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        Fmt.fill(fb, "player", p.getName(), "amount", amount));
            } catch (Throwable t) {
                return false;
            }
        }
        return false;
    }
}
