package ir.snifferland.itemelite;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Melee items: Phantom Reaper, Blood Reaper, Frostbite, Shadow Dagger, Crying Sword. */
public final class SwordsListener implements Listener {
    private final ItemElite plugin;
    private final Random rnd = new Random();

    private final Map<UUID, Long> soulNext = new HashMap<>();
    private final Map<UUID, Long> vanished = new HashMap<>();
    /** frozen players: uuid -> end time */
    private final Map<UUID, Long> frozenPlayers = new HashMap<>();
    /** frozen mobs (AI disabled): uuid -> end time */
    private final Map<UUID, Long> frozenMobs = new HashMap<>();

    public SwordsListener(ItemElite plugin) {
        this.plugin = plugin;
    }

    /** Repeating tasks: freeze upkeep and Night Hunter. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::freezeTick, 4L, 4L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::nightHunterTick, 20L, 20L);
    }

    public void shutdown() {
        for (UUID id : frozenMobs.keySet()) {
            Entity e = Bukkit.getEntity(id);
            if (e instanceof LivingEntity) ((LivingEntity) e).setAI(true);
        }
        frozenMobs.clear();
        frozenPlayers.clear();
    }

    // =====================================================================
    // Right click abilities
    // =====================================================================
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        String id = Items.idOf(p.getInventory().getItemInMainHand());
        if (id == null) return;
        boolean right = a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK;
        switch (id) {
            case Items.PHANTOM_REAPER:
                if (right) blink(p);
                break;
            case Items.BLOOD_REAPER:
                if (right) {
                    e.setUseInteractedBlock(Event.Result.DENY); // do not till the ground
                    slash(p);
                }
                break;
            case Items.SHADOW_DAGGER:
                if (right && p.isSneaking()) vanish(p);
                break;
            default:
                break;
        }
    }

    // ---------------- Phantom Reaper: Phantom Blink ----------------
    private void blink(Player p) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        if (!plugin.checkCooldown(p, "phantom_blink", "Phantom Blink")) return;
        double max = Util.d("phantom_reaper.blink-distance", 6.0);
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTraceEntities(eye, eye.getDirection(), max, 0.4,
                en -> en instanceof Player && !en.equals(p) && ((Player) en).getGameMode() != GameMode.SPECTATOR);
        if (r == null || !(r.getHitEntity() instanceof Player)) {
            Util.actionBar(p, "§cNo player in sight (max " + (int) max + " blocks)");
            return;
        }
        Player t = (Player) r.getHitEntity();
        Location tl = t.getLocation();
        Vector back = Util.flat(tl.getDirection());
        if (back.lengthSquared() < 1.0E-6) back = Util.flat(p.getLocation().getDirection());
        Location dest = tl.clone().add(back.multiply(-1.5));
        Location safe = Util.safeSpot(dest);
        if (safe == null) {
            Util.actionBar(p, "§cDestination is not safe");
            return;
        }
        safe.setYaw(tl.getYaw());
        safe.setPitch(0f);
        Location from = p.getLocation();
        Util.fx(from.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.02, "SOUL");
        p.teleport(safe);
        p.setFallDistance(0f);
        Util.fx(safe.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.02, "SOUL");
        Util.sound(safe, "entity.enderman.teleport", 1f, 0.7f);
        plugin.startCooldown(p, "phantom_blink", Util.d("phantom_reaper.blink-cooldown", 5.0));
    }

    // ---------------- Blood Reaper: Blood Slash ----------------
    private void slash(Player p) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        if (!plugin.checkCooldown(p, "blood_slash", "Blood Slash")) return;
        double range = Util.d("blood_reaper.slash-range", 8.0);
        double dmg = Util.d("blood_reaper.slash-damage", 4.0);
        Location start = p.getEyeLocation().add(0, -0.3, 0);
        Vector dir = start.getDirection().normalize();
        LivingEntity hit = null;
        Location impact = null;
        for (double d = 1.0; d <= range && hit == null; d += 0.5) {
            Location pt = start.clone().add(dir.clone().multiply(d));
            if (!pt.getBlock().isPassable()) break;
            Util.dust(pt, Color.fromRGB(190, 0, 0), 1.6f, 3);
            Util.dust(pt.clone().add(0, 0.4, 0), Color.fromRGB(190, 0, 0), 1.2f, 1);
            impact = pt;
            for (Entity en : pt.getWorld().getNearbyEntities(pt, 0.7, 0.7, 0.7)) {
                if (Util.isEnemy(p, en)) {
                    hit = (LivingEntity) en;
                    break;
                }
            }
        }
        Util.sound(p.getLocation(), "entity.evoker.cast_spell", 1f, 0.6f);
        if (hit != null) {
            hit.damage(dmg, p);
            Location c = hit.getLocation().add(0, 1, 0);
            for (int k = 0; k < 12; k++) Util.dust(c, Color.fromRGB(190, 0, 0), 1.8f, 2);
            Util.sound(c, "entity.player.attack.crit", 1f, 0.8f);
        } else if (impact != null) {
            Util.dust(impact, Color.fromRGB(190, 0, 0), 1.8f, 6);
        }
        plugin.startCooldown(p, "blood_slash", Util.d("blood_reaper.slash-cooldown", 8.0));
    }

    // ---------------- Shadow Dagger: Vanish ----------------
    private void vanish(Player p) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        long lock = (long) (Util.d("shadow_dagger.hit-lock", 5.0) * 1000);
        if (plugin.msSincePvpHit(p) < lock) {
            Util.actionBar(p, "§cYou cannot vanish right after being hit");
            return;
        }
        if (!plugin.checkCooldown(p, "shadow_vanish", "Vanish")) return;
        int secs = Util.i("shadow_dagger.vanish-seconds", 4);
        int ticks = secs * 20;
        Util.give(p, ticks, 0, "INVISIBILITY");
        Util.give(p, ticks, 1, "SPEED");
        final UUID id = p.getUniqueId();
        final long until = System.currentTimeMillis() + secs * 1000L;
        vanished.put(id, until);
        smoke(p.getLocation());
        Util.sound(p.getLocation(), "entity.enderman.teleport", 0.7f, 1.5f);
        plugin.startCooldown(p, "shadow_vanish", Util.d("shadow_dagger.vanish-cooldown", 25.0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Long u = vanished.get(id);
            if (u != null && u.longValue() == until) {
                vanished.remove(id);
                Player pl = Bukkit.getPlayer(id);
                if (pl != null) smoke(pl.getLocation());
            }
        }, ticks);
    }

    private void smoke(Location l) {
        Util.fx(l.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.02, "SMOKE_LARGE", "LARGE_SMOKE");
    }

    // =====================================================================
    // Hit effects
    // =====================================================================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player) || !(e.getEntity() instanceof LivingEntity)) return;
        if (e.getCause() != DamageCause.ENTITY_ATTACK && e.getCause() != DamageCause.ENTITY_SWEEP_ATTACK) return;
        Player p = (Player) e.getDamager();
        LivingEntity v = (LivingEntity) e.getEntity();
        String id = Items.idOf(p.getInventory().getItemInMainHand());
        if (id == null || Util.blocked(p.getLocation())) return;
        long now = System.currentTimeMillis();

        switch (id) {
            case Items.PHANTOM_REAPER: {
                // Soul Drain: +1 heart per hit on players, at most once per interval
                if (!(v instanceof Player)) break;
                Long next = soulNext.get(p.getUniqueId());
                if (next != null && now < next) break;
                soulNext.put(p.getUniqueId(), now + (long) (Util.d("phantom_reaper.soul-drain-interval", 2.0) * 1000));
                e.setDamage(e.getDamage() + Util.d("phantom_reaper.soul-drain-damage", 2.0));
                Util.fx(v.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.03, "SOUL");
                Util.sound(v.getLocation(), "particle.soul_escape", 1f, 1f);
                break;
            }
            case Items.BLOOD_REAPER: {
                // Blood Absorb
                if (rnd.nextDouble() < Util.d("blood_reaper.absorb-chance", 0.2)) {
                    double max = p.getMaxHealth();
                    p.setHealth(Math.min(max, p.getHealth() + Util.d("blood_reaper.absorb-heal", 1.0)));
                    Util.dust(p.getLocation().add(0, 1.2, 0), Color.fromRGB(190, 0, 0), 1.6f, 12);
                    Util.sound(p.getLocation(), "entity.generic.drink", 0.7f, 0.6f);
                }
                break;
            }
            case Items.FROSTBITE:
                freeze(v, (long) (Util.d("frostbite.freeze-seconds", 3.0) * 1000));
                break;
            case Items.SHADOW_DAGGER: {
                Vector facing = Util.flat(v.getLocation().getDirection());
                Vector toAtt = Util.flat(p.getLocation().toVector().subtract(v.getLocation().toVector()));
                if (facing.lengthSquared() > 0 && toAtt.lengthSquared() > 0 && facing.dot(toAtt) < -0.5) {
                    e.setDamage(e.getDamage() * Util.d("shadow_dagger.backstab-multiplier", 1.3));
                    Util.fx(v.getLocation().add(0, 1.2, 0), 12, 0.3, 0.4, 0.3, 0.1, "CRIT");
                }
                Long vu = vanished.get(p.getUniqueId());
                if (vu != null && now < vu) {
                    vanished.remove(p.getUniqueId());
                    Util.remove(p, "INVISIBILITY");
                    Util.give(v, Util.i("shadow_dagger.blindness-seconds", 2) * 20, 0, "BLINDNESS");
                    smoke(p.getLocation());
                }
                break;
            }
            case Items.CRYING_NORMAL:
            case Items.CRYING_RARE:
            case Items.CRYING_EPIC:
            case Items.CRYING_LEGENDARY: {
                String tier = id.substring("crying_".length());
                double target = Util.d("crying.damage." + tier, 12.32);
                // a full-charge Netherite sword hit is 8.0 damage; add the difference
                e.setDamage(Math.max(e.getDamage(), e.getDamage() + (target - 8.0)));
                Util.give(v, Util.i("crying.slow-seconds", 2) * 20, Util.i("crying.slow-amplifier", 3), "SLOWNESS", "SLOW");
                Util.fx(v.getLocation().add(0, 0.3, 0), 8, 0.3, 0.2, 0.3, 0.02, "SOUL_FIRE_FLAME", "SOUL");
                break;
            }
            default:
                break;
        }
    }

    // =====================================================================
    // Frostbite: Absolute Freeze
    // =====================================================================
    private void freeze(LivingEntity v, long ms) {
        long until = System.currentTimeMillis() + ms;
        UUID id = v.getUniqueId();
        if (v instanceof Player) {
            frozenPlayers.put(id, until); // a new hit simply resets the timer (no stacking)
        } else {
            if (!frozenMobs.containsKey(id)) v.setAI(false);
            frozenMobs.put(id, until);
        }
        Location c = v.getLocation().add(0, 1, 0);
        Util.fx(c, 25, 0.4, 0.7, 0.4, 0.02, "SNOWFLAKE");
        Util.sound(v.getLocation(), "entity.player.hurt_freeze", 1f, 1f);
    }

    private void freezeTick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = frozenPlayers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || now >= en.getValue()) {
                it.remove();
                continue;
            }
            Util.fx(p.getLocation().add(0, 1, 0), 6, 0.4, 0.7, 0.4, 0.01, "SNOWFLAKE");
        }
        Iterator<Map.Entry<UUID, Long>> it2 = frozenMobs.entrySet().iterator();
        while (it2.hasNext()) {
            Map.Entry<UUID, Long> en = it2.next();
            Entity ent = Bukkit.getEntity(en.getKey());
            if (!(ent instanceof LivingEntity) || ent.isDead() || now >= en.getValue()) {
                if (ent instanceof LivingEntity) ((LivingEntity) ent).setAI(true);
                it2.remove();
                continue;
            }
            Util.fx(ent.getLocation().add(0, ent.getHeight() / 2, 0), 6, 0.3, 0.4, 0.3, 0.01, "SNOWFLAKE");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Long until = frozenPlayers.get(e.getPlayer().getUniqueId());
        if (until == null) return;
        if (System.currentTimeMillis() >= until) {
            frozenPlayers.remove(e.getPlayer().getUniqueId());
            return;
        }
        Location f = e.getFrom();
        Location t = e.getTo();
        if (t == null) return;
        if (f.getX() != t.getX() || f.getZ() != t.getZ() || t.getY() > f.getY()) {
            t.setX(f.getX());
            t.setZ(f.getZ());
            if (t.getY() > f.getY()) t.setY(f.getY()); // can fall, cannot jump
            e.setTo(t);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        frozenPlayers.remove(id);
        vanished.remove(id);
        soulNext.remove(id);
    }

    // =====================================================================
    // Shadow Dagger: Night Hunter
    // =====================================================================
    private void nightHunterTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!Items.is(p.getInventory().getItemInMainHand(), Items.SHADOW_DAGGER)) continue;
            World w = p.getWorld();
            boolean night = w.getEnvironment() == World.Environment.NORMAL && w.getTime() >= 13000 && w.getTime() <= 23000;
            boolean dark = p.getLocation().getBlock().getLightLevel() <= 7;
            if (night || dark) Util.giveQuiet(p, 60, 0, "SPEED");
        }
    }
}
