package ir.snifferland.teg;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class TegPlugin extends JavaPlugin {
    private static TegPlugin instance;
    private TegStore store;
    private Shops shops;

    public static TegPlugin get() {
        return instance;
    }

    public Shops shops() {
        return shops;
    }

    public TegStore store() {
        return store;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        store = new TegStore(this);
        store.load();
        shops = new Shops(this);

        getServer().getPluginManager().registerEvents(new TegListener(this), this);
        TegCommands cmds = new TegCommands(this);
        for (String name : new String[]{"ecoteg", "giveteg", "rankshop", "coinshop", "teg"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(cmds);
                c.setTabCompleter(cmds);
            }
        }
        // periodic async save of changed balances
        getServer().getScheduler().runTaskTimer(this, () -> store.saveAsyncIfDirty(), 20L * 30, 20L * 30);
        getLogger().info("SnifferTeg enabled.");
    }

    @Override
    public void onDisable() {
        if (store != null) store.saveNow();
    }

    public void reload() {
        reloadConfig();
    }
}
