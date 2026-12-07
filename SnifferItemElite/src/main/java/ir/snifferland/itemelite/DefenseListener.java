package ir.snifferland.itemelite;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Void Crusher (crossbow) and Toxic Guardian (shield). */
public final class DefenseListener implements Listener {
    private final ItemElite plugin;
    private final Random rnd = new Random();
    /** players protected by Void Protection until the given time */
    private final Map<UUID, Long> shielded = new HashMap<>();
    private final Map<UUID, Long> clickDebounce = new HashMap<>();

    public DefenseListener(ItemElite plugin) {
        this.plugin = plugin;
    }

    // =====================================================================
    // Void Crusher
    // =====================================================================
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        if (!Items.is(p.getInventory().getItemInMainHand(), Items.VOID_CRUSHER)) return;
        boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
        boolean left = e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK;
        long now = System.currentTimeMillis();
        Long last = clickDebounce.get(p.getUniqueId());
        if (last != null && now - last < 200) return;

        if (right && !p.isSneaking()) {
            clickDebounce.put(p.getUniqueId(), now);
            voidSmash(p); // the crossbow still charges normally
        } else if (left && p.isSneaking()) {
            clickDebounce.put(p.getUniqueId(), now);
            e.setCancelled(true);
            gravityCrush(p);
        }
    }

    private void voidSmash(Player p) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        if (!plugin.checkCooldown(p, "void_smash", "Void Smash")) return;
        double radius = Util.d("void_crusher.smash-radius", 5.0);
        double dmg = Util.d("void_crusher.smash-damage", 6.0);
        Location c = p.getLocation();
        for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
            if (!Util.isEnemy(p, en) || en.getLocation().distance(c) > radius) continue;
            LivingEntity le = (LivingEntity) en;
            le.damage(dmg, p);
            Vector away = le.getLocation().toVector().subtract(c.toVector());
            if (away.lengthSquared() < 1.0E-4) away = new Vector(0, 1, 0);
            le.setVelocity(le.getVelocity().add(away.normalize().multiply(0.8).setY(0.4)));
        }
        for (double r = 1; r <= radius; r += 1) Util.ring(c, r, (int) (r * 8), Color.fromRGB(120, 0, 190), 1.6f);
        Util.fx(c.clone().add(0, 1, 0), 40, radius / 2, 0.6, radius / 2, 0.4, "PORTAL");
        Util.fx(c.clone().add(0, 0.5, 0), 3, 1.5, 0.2, 1.5, 0.0, "EXPLOSION_LARGE", "EXPLOSION");
        Util.sound(c, "entity.generic.explode", 1f, 0.7f);
        plugin.startCooldown(p, "void_smash", Util.d("void_crusher.smash-cooldown", 12.0));
    }

    private void gravityCrush(final Player p) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        if (!plugin.checkCooldown(p, "void_gravity", "Gravity Crush")) return;
        final double radius = Util.d("void_crusher.gravity-radius", 6.0);
        final int total = Util.i("void_crusher.gravity-duration", 2) * 20;
        plugin.startCooldown(p, "void_gravity", Util.d("void_crusher.gravity-cooldown", 18.0));
        Util.sound(p.getLocation(), "entity.enderman.scream", 0.6f, 0.5f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t >= total) {
                    cancel();
                    return;
                }
                t += 2;
                Location c = p.getLocation();
                Util.ring(c, radius, 24, Color.fromRGB(110, 0, 180), 1.4f);
                for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
                    if (!Util.isEnemy(p, en)) continue;
                    LivingEntity le = (LivingEntity) en;
                    Vector pull = c.toVector().subtract(le.getLocation().toVector());
                    if (pull.lengthSquared() < 1.0) continue;
                    le.setVelocity(pull.normalize().multiply(0.45).setY(0.1));
                    Util.fx(le.getLocation().add(0, 1, 0), 4, 0.3, 0.5, 0.3, 0.2, "PORTAL");
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    /** Void Protection: while holding the crossbow, a hit has a chance to create a 2s shield. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAnyDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        final Player p = (Player) e.getEntity();
        long now = System.currentTimeMillis();
        Long until = shielded.get(p.getUniqueId());
        if (until != null) {
            if (now < until) {
                e.setCancelled(true);
                return;
            }
            shielded.remove(p.getUniqueId());
        }
        if (!(e instanceof EntityDamageByEntityEvent)) return;
        boolean holding = Items.is(p.getInventory().getItemInMainHand(), Items.VOID_CRUSHER)
                || Items.is(p.getInventory().getItemInOffHand(), Items.VOID_CRUSHER);
        if (!holding || Util.blocked(p.getLocation())) return;
        if (rnd.nextDouble() >= Util.d("void_crusher.protection-chance", 0.15)) return;

        int secs = Util.i("void_crusher.protection-duration", 2);
        shielded.put(p.getUniqueId(), now + secs * 1000L);
        e.setCancelled(true);
        Util.sound(p.getLocation(), "block.beacon.activate", 1f, 0.5f);
        final int total = secs * 20;
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t >= total) {
                    cancel();
                    return;
                }
                t += 4;
                Location c = p.getLocation();
                Util.ring(c.clone().add(0, 0.2, 0), 0.9, 12, Color.fromRGB(40, 0, 60), 1.4f);
                Util.ring(c.clone().add(0, 1.0, 0), 0.9, 12, Color.fromRGB(40, 0, 60), 1.4f);
                Util.ring(c.clone().add(0, 1.8, 0), 0.7, 10, Color.fromRGB(40, 0, 60), 1.4f);
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    // =====================================================================
    // Toxic Guardian: Toxic Revenge
    // =====================================================================
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onShieldBlock(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Player v = (Player) e.getEntity();
        if (!v.isBlocking()) return;
        ItemStack main = v.getInventory().getItemInMainHand();
        ItemStack raised = main.getType() == Material.SHIELD ? main : v.getInventory().getItemInOffHand();
        if (!Items.is(raised, Items.TOXIC_GUARDIAN) || Util.blocked(v.getLocation())) return;

        Entity d = e.getDamager();
        LivingEntity attacker = null;
        if (d instanceof LivingEntity) {
            attacker = (LivingEntity) d;
        } else if (d instanceof Projectile) {
            ProjectileSource s = ((Projectile) d).getShooter();
            if (s instanceof LivingEntity) attacker = (LivingEntity) s;
        }
        if (attacker == null || attacker.equals(v)) return;

        // only hits from the front are blocked by a shield
        Vector face = v.getLocation().getDirection();
        Vector toDamager = d.getLocation().toVector().subtract(v.getLocation().toVector());
        if (toDamager.lengthSquared() > 0 && face.dot(toDamager.normalize()) < 0) return;

        int ticks = Util.i("toxic_guardian.poison-seconds", 2) * 20;
        int amp = Util.i("toxic_guardian.poison-amplifier", 1);
        Util.give(attacker, ticks, amp, "POISON");
        Util.dust(attacker.getLocation().add(0, 1.2, 0), Color.fromRGB(40, 160, 40), 1.6f, 12);
        Util.sound(v.getLocation(), "entity.spider.ambient", 0.8f, 0.6f);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        shielded.remove(e.getPlayer().getUniqueId());
        Bukkit.getScheduler(); // keep import tidy
    }
}
