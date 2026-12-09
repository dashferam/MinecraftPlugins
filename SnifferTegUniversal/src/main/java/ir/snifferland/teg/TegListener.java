package ir.snifferland.teg;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class TegListener implements Listener {
    private final TegPlugin plugin;

    public TegListener(TegPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.store().rememberName(e.getPlayer().getUniqueId(), e.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu)) return;
        e.setCancelled(true); // nothing can be taken out of / moved into a shop menu
        if (e.getClickedInventory() != top || !(e.getWhoClicked() instanceof Player)) return;
        ((Menu) top.getHolder()).click(e.getSlot(), (Player) e.getWhoClicked());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    /** Right click an enchanted emerald voucher to redeem it. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        long value = plugin.shops().voucherValue(hand);
        if (value < 0) return;
        e.setCancelled(true);
        // consume first, then pay (no duplication)
        if (hand.getAmount() <= 1) p.getInventory().setItemInMainHand(null);
        else hand.setAmount(hand.getAmount() - 1);
        long bal = plugin.store().add(p.getUniqueId(), value);
        plugin.shops().send(p, "voucher-redeemed", "amount", Fmt.compact(value), "balance", Fmt.full(bal));
    }
}
