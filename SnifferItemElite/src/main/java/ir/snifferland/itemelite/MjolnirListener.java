package ir.snifferland.itemelite;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mjolnir (limited) and Mjolnir OP (unlimited).
 * Shift + Right Click: Thunder Strike, Right Click: Arrow Storm, Shift + Left Click: Thunder Dash.
 * Use counters and lock timers are kept here (not cleared on logout) so relogging does not reset them.
 */
public final class MjolnirListener implements Listener {
    private final ItemElite plugin;
    private final Map<String, Integer> uses = new HashMap<>();
    private final Map<String, Long> lockedUntil = new HashMap<>();
    private final Map<UUID, Long> noFallUntil = new HashMap<>();
    private final Map<UUID, Long> debounce = new HashMap<>();

    public MjolnirListener(ItemElite plugin) {
        this.plugin = plugin;
    }

    private static boolean isMjolnir(ItemStack it) {
        String id = Items.idOf(it);
        return Items.MJOLNIR.equals(id) || Items.MJOLNIR_OP.equals(id);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!isMjolnir(hand)) return;
        boolean op = Items.is(hand, Items.MJOLNIR_OP);
        boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
        boolean left = e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK;

        if (right) {
            e.setCancelled(true); // no stripping logs etc.
            long now = System.currentTimeMillis();
            Long last = debounce.get(p.getUniqueId());
            if (last != null && now - last < 150) return;
            debounce.put(p.getUniqueId(), now);
            if (p.isSneaking()) thunderStrike(p, op);
            else arrowStorm(p, op);
        } else if (left && p.isSneaking()) {
            e.setCancelled(true);
            long now = System.currentTimeMillis();
            Long last = debounce.get(p.getUniqueId());
            if (last != null && now - last < 150) return;
            debounce.put(p.getUniqueId(), now);
            thunderDash(p, op);
        }
    }

    /** Counts one use. Returns false (and shows the remaining time) while the ability is locked. */
    private boolean useLimited(Player p, String ability, String label, int max, double lockSeconds) {
        String key = p.getUniqueId() + ":" + ability;
        Long until = lockedUntil.get(key);
        long now = System.currentTimeMillis();
        if (until != null) {
            if (now < until) {
                Util.actionBar(p, "§c" + label + " §7cooldown: §f" + ((until - now + 999) / 1000) + "s");
                return false;
            }
            lockedUntil.remove(key);
            uses.remove(key);
        }
        int n = uses.merge(key, 1, Integer::sum);
        int left = max - n;
        if (left <= 0) {
            lockedUntil.put(key, now + (long) (lockSeconds * 1000));
            uses.remove(key);
            Util.actionBar(p, "§6" + label + " §7- last use, cooldown started");
        } else {
            Util.actionBar(p, "§6" + label + " §7uses left: §f" + left);
        }
        return true;
    }

    // ---------------------------------------------------------------- Thunder Strike
    private void thunderStrike(Player p, boolean op) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        Block target = p.getTargetBlockExact(Util.i("mjolnir.thunder-range", 60));
        if (target == null) {
            Util.actionBar(p, "§cLook at a block");
            return;
        }
        if (!op && !useLimited(p, "thunder", "Thunder Strike",
                Util.i("mjolnir.thunder-max-uses", 10), Util.d("mjolnir.thunder-cooldown", 180.0))) return;
        Location at = target.getLocation().add(0.5, 1, 0.5);
        if (at.getWorld() != null) at.getWorld().strikeLightning(at);
    }

    // ---------------------------------------------------------------- Arrow Storm
    private void arrowStorm(final Player p, boolean op) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        int need = Util.i("mjolnir.arrows-per-use", 2);
        if (!op) {
            PlayerInventory inv = p.getInventory();
            if (!inv.contains(Material.ARROW, need)) {
                Util.actionBar(p, "§cYou need " + need + " arrows");
                return;
            }
            inv.removeItem(new ItemStack(Material.ARROW, need));
        }
        final double speed = Util.d("mjolnir.arrow-speed", 3.0);
        fireArrow(p, speed);
        Util.sound(p.getLocation(), "entity.arrow.shoot", 1f, 1f);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            fireArrow(p, speed);
            Util.sound(p.getLocation(), "entity.arrow.shoot", 1f, 1.2f);
        }, Util.i("mjolnir.arrow-delay-ticks", 3));
    }

    private void fireArrow(Player p, double speed) {
        Arrow a = p.launchProjectile(Arrow.class, p.getEyeLocation().getDirection().multiply(speed));
        a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        a.setShooter(p);
    }

    // ---------------------------------------------------------------- Thunder Dash
    private void thunderDash(Player p, boolean op) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        if (!op && !useLimited(p, "dash", "Thunder Dash",
                Util.i("mjolnir.dash-max-uses", 30), Util.d("mjolnir.dash-cooldown", 120.0))) return;
        Vector dir = Util.flat(p.getEyeLocation().getDirection());
        Vector v = dir.multiply(Util.d("mjolnir.dash-horizontal", 2.0)).setY(Util.d("mjolnir.dash-vertical", 1.0));
        p.setVelocity(v);
        p.setFallDistance(0f);
        noFallUntil.put(p.getUniqueId(), System.currentTimeMillis() + 6000);
        Location l = p.getLocation();
        Util.sound(l, "item.trident.riptide_3", 1f, 1f);
        Util.dust(l.clone().add(0, 1, 0), Color.fromRGB(255, 240, 120), 1.5f, 20);
        Util.fx(l.clone().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.2, "ELECTRIC_SPARK", "CRIT");
    }

    /** No fall damage right after a Thunder Dash. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player)) return;
        Long until = noFallUntil.get(e.getEntity().getUniqueId());
        if (until != null && System.currentTimeMillis() < until) {
            e.setCancelled(true);
            noFallUntil.remove(e.getEntity().getUniqueId());
        }
    }
}
