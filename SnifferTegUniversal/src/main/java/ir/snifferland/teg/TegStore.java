package ir.snifferland.teg;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Teg balances, stored in plugins/SnifferTeg/balances.yml. Accessed from the main thread only. */
public final class TegStore {
    public static final long MAX = 1_000_000_000_000_000L; // 1e15

    private final TegPlugin plugin;
    private final File file;
    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private boolean dirty;

    public TegStore(TegPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
    }

    public void load() {
        balances.clear();
        names.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                balances.put(id, y.getLong(k + ".balance", 0L));
                String n = y.getString(k + ".name");
                if (n != null) names.put(id, n);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private YamlConfiguration snapshot() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Long> e : balances.entrySet()) {
            String k = e.getKey().toString();
            y.set(k + ".balance", e.getValue());
            String n = names.get(e.getKey());
            if (n != null) y.set(k + ".name", n);
        }
        return y;
    }

    public void saveNow() {
        try {
            plugin.getDataFolder().mkdirs();
            snapshot().save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save balances.yml: " + ex.getMessage());
        }
    }

    public void saveAsyncIfDirty() {
        if (!dirty) return;
        dirty = false;
        final YamlConfiguration y = snapshot();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getDataFolder().mkdirs();
                y.save(file);
            } catch (IOException ex) {
                plugin.getLogger().severe("Could not save balances.yml: " + ex.getMessage());
                dirty = true;
            }
        });
    }

    public boolean knows(UUID id) {
        return balances.containsKey(id);
    }

    public long get(UUID id) {
        return balances.getOrDefault(id, 0L);
    }

    public void rememberName(UUID id, String name) {
        if (name != null && !name.equals(names.put(id, name))) dirty = true;
    }

    public void set(UUID id, long amount) {
        balances.put(id, Math.max(0L, Math.min(MAX, amount)));
        dirty = true;
    }

    public long add(UUID id, long amount) {
        set(id, get(id) + amount);
        return get(id);
    }

    /** Takes exactly {@code amount}; returns false (and changes nothing) if the balance is too low. */
    public boolean take(UUID id, long amount) {
        long cur = get(id);
        if (cur < amount) return false;
        set(id, cur - amount);
        return true;
    }
}
