package ir.snifferland.itemelite;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /itemelite give <player> <item> [amount] | list | reload */
public final class ItemCommand implements CommandExecutor, TabCompleter {
    private final ItemElite plugin;

    public ItemCommand(ItemElite plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("itemelite.admin")) {
            sender.sendMessage("§cYou do not have permission.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("§6/itemelite give <player> <item> [amount] §7| §6list §7| §6reload");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("list")) {
            sender.sendMessage("§6Items: §f" + String.join("§7, §f", Items.TAB_NAMES));
            return true;
        }
        if (sub.equals("reload")) {
            plugin.reload();
            sender.sendMessage("§aConfig reloaded.");
            return true;
        }
        if (!sub.equals("give") || args.length < 3) {
            sender.sendMessage("§cUsage: /itemelite give <player> <item> [amount]");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§cPlayer not found: " + args[1]);
            return true;
        }
        String id = Items.resolve(args[2]);
        if (id == null) {
            sender.sendMessage("§cUnknown item. Use /itemelite list");
            return true;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(16, Integer.parseInt(args[3])));
            } catch (NumberFormatException e) {
                sender.sendMessage("§cAmount must be a number.");
                return true;
            }
        }
        // optional "only one copy on the server" for Phantom Reaper
        if (id.equals(Items.PHANTOM_REAPER) && plugin.getConfig().getBoolean("phantom_reaper.unique", false)) {
            if (plugin.isIssued(id)) {
                sender.sendMessage("§cPhantom Reaper is unique and was already given out. "
                        + "Set issued.phantom_reaper to false in data.yml to allow it again.");
                return true;
            }
            amount = 1;
            plugin.setIssued(id, true);
        }
        for (int k = 0; k < amount; k++) {
            ItemStack it = Items.create(id);
            Map<Integer, ItemStack> left = target.getInventory().addItem(it);
            for (ItemStack rest : left.values()) target.getWorld().dropItemNaturally(target.getLocation(), rest);
        }
        sender.sendMessage("§aGave " + amount + "x " + id + " to " + target.getName());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("itemelite.admin")) return out;
        if (args.length == 1) {
            out.addAll(Arrays.asList("give", "list", "reload"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            out.addAll(Items.TAB_NAMES);
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
