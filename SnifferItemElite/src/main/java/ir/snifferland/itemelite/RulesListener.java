package ir.snifferland.itemelite;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Enchantment restrictions, "uncraftable", smithing upgrades (keep the id) and the PvP combat tag. */
public final class RulesListener implements Listener {
    /** dummy enchantment used for the glint on 1.20.4 and older; never rejected by the rules */
    public static final String GLINT_FALLBACK = "luck_of_the_sea";

    private static final Map<String, Set<String>> ALLOWED = new HashMap<>();

    static {
        ALLOWED.put(Items.FROSTBITE, set("sharpness", "fire_aspect", "knockback", "unbreaking", "mending", "looting"));
        ALLOWED.put(Items.VOIDWALKER, set("power", "punch", "flame", "unbreaking", "mending", "infinity"));
        ALLOWED.put(Items.BLAST_CROSSBOW, set("quick_charge", "unbreaking", "mending", "multishot", "piercing"));
    }

    private static Set<String> set(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    private final ItemElite plugin;

    public RulesListener(ItemElite plugin) {
        this.plugin = plugin;
    }

    private static boolean allowed(String id, Enchantment e) {
        Set<String> ok = ALLOWED.get(id);
        if (ok == null) return true;
        String k = Util.keyOf(e);
        return k.equals(GLINT_FALLBACK) || ok.contains(k);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack r = e.getResult();
        String id = Items.idOf(r);
        if (id == null || !ALLOWED.containsKey(id)) return;
        for (Enchantment en : r.getEnchantments().keySet()) {
            if (!allowed(id, en)) {
                e.setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onEnchantTable(EnchantItemEvent e) {
        String id = Items.idOf(e.getItem());
        if (id == null || !ALLOWED.containsKey(id)) return;
        Iterator<Enchantment> it = e.getEnchantsToAdd().keySet().iterator();
        while (it.hasNext()) {
            if (!allowed(id, it.next())) it.remove();
        }
    }

    /** Custom items cannot be used as crafting ingredients (uncraftable / no duplication). */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack s : e.getInventory().getMatrix()) {
            if (Items.idOf(s) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    /** Netherite upgrade must keep the item id so abilities survive. */
    @EventHandler
    public void onSmithing(PrepareSmithingEvent e) {
        ItemStack res = e.getResult();
        if (res == null) return;
        SmithingInventory inv = e.getInventory();
        String id = Items.idOf(inv.getInputEquipment());
        if (id == null || Items.idOf(res) != null) return;
        ItemMeta m = res.getItemMeta();
        if (m == null) return;
        m.getPersistentDataContainer().set(Items.ID_KEY, PersistentDataType.STRING, id);
        res.setItemMeta(m);
        e.setResult(res);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Player victim = (Player) e.getEntity();
        Player att = Util.attackerPlayer(e.getDamager());
        if (att != null && !att.equals(victim)) plugin.markPvpHit(victim);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.forget(e.getPlayer().getUniqueId());
    }
}
