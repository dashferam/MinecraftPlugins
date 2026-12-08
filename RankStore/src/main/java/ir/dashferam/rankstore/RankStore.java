package ir.dashferam.rankstore;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class RankStore extends JavaPlugin implements Listener {

    private static final String TITLE = "&6&lRank";

    // slot = position in the 6-row (54 slot) menu
    private record Rank(String name, String color, Material box, String price, int slot) {}

    private static final List<Rank> RANKS = List.of(
            // Top row
            new Rank("Iron",      "&f", Material.WHITE_SHULKER_BOX,      "100,000", 11),
            new Rank("Gold",      "&e", Material.YELLOW_SHULKER_BOX,     "130,000", 12),
            new Rank("Diamond",   "&b", Material.LIGHT_BLUE_SHULKER_BOX, "200,000", 13),
            new Rank("Netherite", "&0", Material.BLACK_SHULKER_BOX,      "480,000", 14), // change to &8 if too dark to read
            new Rank("Sniffer",   "&a", Material.LIME_SHULKER_BOX,       "700,000", 15),
            // Bottom row
            new Rank("Elite",     "&b", Material.LIGHT_BLUE_SHULKER_BOX, "160,000", 20),
            new Rank("Astra",     "&5", Material.PURPLE_SHULKER_BOX,     "290,000", 21),
            new Rank("Legend",    "&e", Material.YELLOW_SHULKER_BOX,     "380,000", 22),
            new Rank("Regent",    "&6", Material.ORANGE_SHULKER_BOX,     "580,000", 23),
            new Rank("Sponsor",   "&a", Material.LIME_SHULKER_BOX,       "850,000", 24)
    );

    private static final List<String> MESSAGE = List.of(
            "&6&l» &e&lBaraye kharid-e rank mitoonid az in ID haye zir ya link-e rank bekharid",
            "&fweb: &7Coming soon",
            "&fTelegram: &b@dashferam",
            "&fDiscord: &7Coming soon"
    );

    private static class MenuHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("RankStore enabled.");
    }

    private static String c(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        openMenu(player);
        return true;
    }

    private void openMenu(Player player) {
        Inventory inv = Bukkit.createInventory(new MenuHolder(), 54, c(TITLE));
        for (Rank r : RANKS) {
            ItemStack item = new ItemStack(r.box());
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(c(r.color() + "&l" + r.name()));
            meta.setLore(List.of(
                    c("&7Price: &f" + r.price() + " Toman"),
                    "",
                    c("&eClick for purchase info")
            ));
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
            inv.setItem(r.slot(), item);
        }
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof MenuHolder)) return;
        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player player)) return;
        if (e.getClickedInventory() == null
                || !(e.getClickedInventory().getHolder() instanceof MenuHolder)) return;

        for (Rank r : RANKS) {
            if (r.slot() == e.getRawSlot()) {
                Bukkit.getScheduler().runTask(this, () -> {
                    player.closeInventory();
                    for (String line : MESSAGE) {
                        player.sendMessage(c(line));
                    }
                });
                return;
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof MenuHolder) {
            e.setCancelled(true);
        }
    }
}
