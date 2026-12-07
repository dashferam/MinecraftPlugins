package ir.snifferland.itemelite;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ItemElite extends JavaPlugin {
    private static ItemElite instance;

    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Map<UUID, Long> pvpHit = new HashMap<>();
    private YamlConfiguration data;
    private File dataFile;

    private SwordsListener swords;
    private ArmorListener armor;

    public static ItemElite get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        Items.init(this);
        loadData();

        swords = new SwordsListener(this);
        armor = new ArmorListener(this);
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new RulesListener(this), this);
        pm.registerEvents(swords, this);
        pm.registerEvents(new RangedListener(this), this);
        pm.registerEvents(new DefenseListener(this), this);
        pm.registerEvents(armor, this);
        pm.registerEvents(new MjolnirListener(this), this);
        swords.start();
        armor.start();

        PluginCommand cmd = getCommand("itemelite");
        if (cmd != null) {
            ItemCommand ic = new ItemCommand(this);
            cmd.setExecutor(ic);
            cmd.setTabCompleter(ic);
        }
        getLogger().info("ItemElite enabled.");
    }

    @Override
    public void onDisable() {
        if (swords != null) swords.shutdown();
        if (armor != null) armor.shutdown();
    }

    // ---------- cooldowns ----------
    public long remainingMs(Player p, String key) {
        Map<String, Long> m = cooldowns.get(p.getUniqueId());
        if (m == null) return 0;
        Long until = m.get(key);
        if (until == null) return 0;
        return Math.max(0, until - System.currentTimeMillis());
    }

    public boolean ready(Player p, String key) {
        return remainingMs(p, key) <= 0;
    }

    public void startCooldown(Player p, String key, double seconds) {
        cooldowns.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>())
                .put(key, System.currentTimeMillis() + (long) (seconds * 1000));
    }

    /** Returns true when ready. Otherwise shows the remaining time on the action bar and returns false. */
    public boolean checkCooldown(Player p, String key, String label) {
        long r = remainingMs(p, key);
        if (r <= 0) return true;
        Util.actionBar(p, "§c" + label + " §7cooldown: §f" + String.format(Locale.US, "%.1f", r / 1000.0) + "s");
        return false;
    }

    // ---------- PvP combat tag ----------
    public void markPvpHit(Player p) {
        pvpHit.put(p.getUniqueId(), System.currentTimeMillis());
    }

    public long msSincePvpHit(Player p) {
        Long t = pvpHit.get(p.getUniqueId());
        return t == null ? Long.MAX_VALUE : System.currentTimeMillis() - t;
    }

    public void forget(UUID id) {
        cooldowns.remove(id);
        pvpHit.remove(id);
    }

    // ---------- small persistent store (unique items) ----------
    private void loadData() {
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
    }

    public boolean isIssued(String id) {
        return data.getBoolean("issued." + id, false);
    }

    public void setIssued(String id, boolean v) {
        data.set("issued." + id, v);
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    public void reload() {
        reloadConfig();
        loadData();
    }

    @SuppressWarnings("unused")
    private static void unused() {
        Bukkit.getName();
    }
}
