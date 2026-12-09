package ir.snifferland.teg;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class TegCommands implements CommandExecutor, TabCompleter {
    private final TegPlugin plugin;

    public TegCommands(TegPlugin plugin) {
        this.plugin = plugin;
    }

    private String m(String key, Object... kv) {
        return plugin.shops().msg(key, kv);
    }

    private void say(CommandSender s, String key, Object... kv) {
        s.sendMessage(Fmt.text(m(key, kv)));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "ecoteg":
                return eco(sender, args);
            case "giveteg":
                return giveVoucher(sender, args);
            case "rankshop":
                return shop(sender, true);
            case "coinshop":
                return shop(sender, false);
            case "teg":
                if (!(sender instanceof Player)) {
                    say(sender, "player-only");
                    return true;
                }
                say(sender, "balance", "balance", Fmt.full(plugin.store().get(((Player) sender).getUniqueId())));
                return true;
            default:
                return false;
        }
    }

    private boolean shop(CommandSender sender, boolean ranks) {
        if (!(sender instanceof Player)) {
            say(sender, "player-only");
            return true;
        }
        Player p = (Player) sender;
        plugin.store().rememberName(p.getUniqueId(), p.getName());
        if (ranks) plugin.shops().openRanks(p);
        else plugin.shops().openCoins(p);
        return true;
    }

    // ---------------------------------------------------------------- /ecoteg
    private OfflinePlayer target(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        return off;
    }

    private boolean eco(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Fmt.text("&7/ecoteg give|take <player> <amount>, /ecoteg reset <player>, /ecoteg reload"));
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            plugin.reload();
            say(sender, "reloaded");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(Fmt.text("&7/ecoteg " + sub + " <player>" + (sub.equals("reset") ? "" : " <amount>")));
            return true;
        }
        OfflinePlayer t = target(args[1]);
        if (t == null) {
            say(sender, "unknown-player");
            return true;
        }
        String name = t.getName() != null ? t.getName() : args[1];
        Player online = t.getPlayer();
        TegStore st = plugin.store();
        switch (sub) {
            case "give": {
                long amt = args.length > 2 ? Fmt.parse(args[2]) : -1;
                if (amt < 0) {
                    say(sender, "invalid-amount");
                    return true;
                }
                long bal = st.add(t.getUniqueId(), amt);
                st.rememberName(t.getUniqueId(), name);
                say(sender, "given", "amount", Fmt.full(amt), "player", name, "balance", Fmt.full(bal));
                if (online != null) plugin.shops().send(online, "received", "amount", Fmt.full(amt), "balance", Fmt.full(bal));
                return true;
            }
            case "take": {
                long amt = args.length > 2 ? Fmt.parse(args[2]) : -1;
                if (amt < 0) {
                    say(sender, "invalid-amount");
                    return true;
                }
                long cur = st.get(t.getUniqueId());
                long took = Math.min(cur, amt); // never below 0
                st.set(t.getUniqueId(), cur - took);
                say(sender, "taken", "amount", Fmt.full(took), "player", name, "balance", Fmt.full(cur - took));
                if (online != null) plugin.shops().send(online, "lost", "amount", Fmt.full(took), "balance", Fmt.full(cur - took));
                return true;
            }
            case "reset": {
                st.set(t.getUniqueId(), 0);
                say(sender, "reset", "player", name);
                return true;
            }
            default:
                sender.sendMessage(Fmt.text("&7/ecoteg give|take|reset|reload"));
                return true;
        }
    }

    // ---------------------------------------------------------------- /giveteg
    private boolean giveVoucher(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Fmt.text("&7/giveteg <player> <amount>"));
            return true;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) {
            say(sender, "unknown-player");
            return true;
        }
        long amt = Fmt.parse(args[1]);
        if (amt < 0) {
            say(sender, "invalid-amount");
            return true;
        }
        ItemStack item = plugin.shops().voucher(amt);
        Map<Integer, ItemStack> left = t.getInventory().addItem(item);
        for (ItemStack rest : left.values()) t.getWorld().dropItemNaturally(t.getLocation(), rest);
        say(sender, "voucher-given", "player", t.getName(), "amount", Fmt.compact(amt));
        plugin.shops().send(t, "voucher-received", "amount", Fmt.compact(amt));
        return true;
    }

    // ---------------------------------------------------------------- tab
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("ecoteg")) {
            if (args.length == 1) {
                for (String s : List.of("give", "take", "reset", "reload")) add(out, s, args[0]);
            } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
                players(out, args[1]);
            } else if (args.length == 3 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))) {
                for (String s : List.of("100", "1000", "10000", "999999")) add(out, s, args[2]);
            }
        } else if (name.equals("giveteg")) {
            if (args.length == 1) players(out, args[0]);
            else if (args.length == 2) for (String s : List.of("100", "1000", "9999999")) add(out, s, args[1]);
        }
        return out;
    }

    private void players(List<String> out, String prefix) {
        for (Player p : Bukkit.getOnlinePlayers()) add(out, p.getName(), prefix);
    }

    private void add(List<String> out, String s, String prefix) {
        if (s.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) out.add(s);
    }
}
