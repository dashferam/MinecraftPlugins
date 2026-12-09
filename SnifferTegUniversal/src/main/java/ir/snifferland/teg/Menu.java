package ir.snifferland.teg;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** A clickable chest menu. */
public final class Menu implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();

    public Menu(int rows, Component title) {
        this.inv = Bukkit.createInventory(this, rows * 9, title);
    }

    public void set(int slot, ItemStack item, Consumer<Player> onClick) {
        inv.setItem(slot, item);
        if (onClick != null) actions.put(slot, onClick);
    }

    public void click(int slot, Player p) {
        Consumer<Player> c = actions.get(slot);
        if (c != null) c.accept(p);
    }

    public void open(Player p) {
        p.openInventory(inv);
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
