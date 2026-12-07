package ir.snifferland.itemelite;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Armor: Windrunner (boots) and Phoenix Heart (chestplate). */
public final class ArmorListener implements Listener {
    private final ItemElite plugin;

    /** players whose allowFlight we turned on (used for the double jump trick) */
    private final Set<UUID> granted = new HashSet<>();
    /** no fall damage until the first landing after an ability: uuid -> time the ability was used */
    private final Map<UUID, Long> noFall = new HashMap<>();
    private final Map<UUID, Long> sneakStart = new HashMap<>();

    public ArmorListener(ItemElite plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::flightTick, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::passiveTick, 20L, 10L);
    }

    public void shutdown() {
        for (UUID id : granted) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)) {
                p.setAllowFlight(false);
            }
        }
        granted.clear();
    }

    private static boolean wearsWindrunner(Player p) {
        return Items.is(p.getInventory().getBoots(), Items.WINDRUNNER);
    }

    private static boolean eligible(Player p) {
        GameMode g = p.getGameMode();
        return (g == GameMode.SURVIVAL || g == GameMode.ADVENTURE) && !p.isGliding() && !Util.blocked(p.getLocation());
    }

    // =====================================================================
    // Periodic: flight grant for the double jump, fall-damage cleanup
    // =====================================================================
    @SuppressWarnings("deprecation")
    private void flightTick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            boolean wear = wearsWindrunner(p) && eligible(p);
            if (wear) {
                // grant a "flight" toggle on the ground so a second Space press in the air can be intercepted
                if (p.isOnGround() && !p.getAllowFlight()) {
                    p.setAllowFlight(true);
                    granted.add(id);
                }
            } else if (granted.remove(id)) {
                if (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) {
                    p.setAllowFlight(false);
                    p.setFlying(false);
                }
            }
            Long nf = noFall.get(id);
            if (nf != null && p.isOnGround() && now - nf > 400) noFall.remove(id);
        }
    }

    /** Light Step (Speed I), Phoenix Warmth (Fire Resistance), Phoenix Wrath (Strength I under 3 hearts). */
    private void passiveTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (wearsWindrunner(p) && !Util.blocked(p.getLocation())) {
                Util.giveQuiet(p, 60, 0, "SPEED");
            }
            if (Items.is(p.getInventory().getChestplate(), Items.PHOENIX_HEART)) {
                Util.giveQuiet(p, 60, 0, "FIRE_RESISTANCE");
                if (p.getHealth() <= Util.d("phoenix_heart.rage-health", 6.0)) {
                    Util.giveQuiet(p, 40, 0, "INCREASE_DAMAGE", "STRENGTH");
                }
            }
        }
    }

    // =====================================================================
    // Windrunner: Double Jump
    // =====================================================================
    @EventHandler(ignoreCancelled = true)
    public void onFlightToggle(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!granted.contains(id) || !e.isFlying()) return;
        // never let the player actually fly
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (!wearsWindrunner(p) || !eligible(p) || Util.inLiquid(p)) return;
        if (!plugin.checkCooldown(p, "wind_jump", "Double Jump")) return;

        Vector dir = Util.flat(p.getLocation().getDirection()).multiply(0.7);
        p.setVelocity(new Vector(dir.getX(), 0.9, dir.getZ()));
        noFall.put(p.getUniqueId(), System.currentTimeMillis());
        Util.fx(p.getLocation(), 12, 0.3, 0.05, 0.3, 0.02, "CLOUD");
        Util.sound(p.getLocation(), "entity.phantom.flap", 1f, 1.3f);
        plugin.startCooldown(p, "wind_jump", Util.d("windrunner.jump-cooldown", 6.0));
    }

    // =====================================================================
    // Windrunner: Dash (tap Sneak) / Storm Landing (hold Sneak)
    // =====================================================================
    @SuppressWarnings("deprecation")
    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        final Player p = e.getPlayer();
        final UUID id = p.getUniqueId();
        if (e.isSneaking()) {
            if (!wearsWindrunner(p) || !eligible(p) || p.isOnGround() || Util.inLiquid(p)) return;
            final long stamp = System.currentTimeMillis();
            sneakStart.put(id, stamp);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Long s = sneakStart.get(id);
                if (s == null || s.longValue() != stamp) return; // released earlier -> it was a Dash
                sneakStart.remove(id);
                if (!p.isOnline() || !p.isSneaking() || p.isOnGround()) return;
                stormLanding(p);
            }, 10L);
        } else {
            Long s = sneakStart.remove(id);
            if (s != null && System.currentTimeMillis() - s < 500) dash(p);
        }
    }

    private void dash(final Player p) {
        if (!wearsWindrunner(p) || !eligible(p) || Util.inLiquid(p)) return;
        long lock = (long) (Util.d("windrunner.dash-pvp-lock", 3.0) * 1000);
        if (plugin.msSincePvpHit(p) < lock) {
            Util.actionBar(p, "§cDash is locked after being hit");
            return;
        }
        if (!plugin.checkCooldown(p, "wind_dash", "Wind Dash")) return;
        Vector dir = Util.flat(p.getLocation().getDirection());
        if (dir.lengthSquared() < 1.0E-6) return;
        double speed = Util.d("windrunner.dash-speed", 0.55);
        p.setVelocity(dir.multiply(speed).setY(0.05));
        noFall.put(p.getUniqueId(), System.currentTimeMillis());
        plugin.startCooldown(p, "wind_dash", Util.d("windrunner.dash-cooldown", 10.0));
        Util.sound(p.getLocation(), "entity.ender_dragon.flap", 0.8f, 1.6f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t++ > 8) {
                    cancel();
                    return;
                }
                Util.fx(p.getLocation().add(0, 0.8, 0), 6, 0.25, 0.4, 0.25, 0.01, "CLOUD");
                Util.dust(p.getLocation().add(0, 0.8, 0), Color.WHITE, 1.4f, 3);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void stormLanding(final Player p) {
        if (!wearsWindrunner(p) || !eligible(p) || Util.inLiquid(p)) return;
        double minH = Util.d("windrunner.storm-min-height", 5.0);
        double h = Util.groundDistance(p.getLocation());
        if (h < minH) return; // not high enough (or over the void)
        if (!plugin.checkCooldown(p, "wind_storm", "Storm Landing")) return;
        plugin.startCooldown(p, "wind_storm", Util.d("windrunner.storm-cooldown", 15.0));
        noFall.put(p.getUniqueId(), System.currentTimeMillis());
        Util.sound(p.getLocation(), "entity.ender_dragon.flap", 1f, 0.5f);
        final double radius = Util.d("windrunner.storm-radius", 4.0);
        final double dmg = Util.d("windrunner.storm-damage", 6.0);

        new BukkitRunnable() {
            int t = 0;

            @SuppressWarnings("deprecation")
            @Override
            public void run() {
                if (!p.isOnline() || t++ > 100) {
                    cancel();
                    return;
                }
                if (p.isOnGround() || Util.inLiquid(p)) {
                    cancel();
                    land(p, radius, dmg);
                    return;
                }
                p.setVelocity(new Vector(0, -2.0, 0));
                Util.fx(p.getLocation().add(0, 1, 0), 4, 0.2, 0.5, 0.2, 0.01, "CLOUD");
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void land(Player p, double radius, double dmg) {
        Location c = p.getLocation();
        for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
            if (!Util.isEnemy(p, en) || en.getLocation().distance(c) > radius) continue;
            LivingEntity le = (LivingEntity) en;
            le.damage(dmg, p);
            Vector away = le.getLocation().toVector().subtract(c.toVector());
            if (away.lengthSquared() < 1.0E-4) away = new Vector(0, 1, 0);
            le.setVelocity(le.getVelocity().add(away.normalize().multiply(1.1).setY(0.45)));
        }
        for (double r = 1; r <= radius; r += 1) {
            for (int k = 0; k < r * 8; k++) {
                double a = 2 * Math.PI * k / (r * 8);
                Util.fx(c.clone().add(Math.cos(a) * r, 0.2, Math.sin(a) * r), 1, 0.05, 0.05, 0.05, 0.02, "CLOUD");
            }
        }
        Util.fx(c, 2, 0.5, 0.1, 0.5, 0.0, "EXPLOSION_LARGE", "EXPLOSION");
        Util.sound(c, "entity.generic.explode", 0.8f, 1.3f);
    }

    /** Fall damage is removed only after using a boots ability, until the first landing. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != DamageCause.FALL || !(e.getEntity() instanceof Player)) return;
        Player p = (Player) e.getEntity();
        if (noFall.containsKey(p.getUniqueId()) && wearsWindrunner(p)) {
            e.setCancelled(true);
            noFall.remove(p.getUniqueId());
        }
    }

    // =====================================================================
    // Phoenix Heart: Rebirth
    // =====================================================================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLethal(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        final Player p = (Player) e.getEntity();
        if (!Items.is(p.getInventory().getChestplate(), Items.PHOENIX_HEART)) return;
        String cause = e.getCause().name();
        if (cause.equals("VOID") || cause.equals("KILL") || cause.equals("SUICIDE")) return; // does not work in the void
        if (p.getLocation().getY() < p.getWorld().getMinHeight()) return;
        if (p.getHealth() - e.getFinalDamage() > 0) return;
        // a Totem of Undying in hand is used first
        if (p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) return;
        if (Util.blocked(p.getLocation())) return;
        if (!plugin.ready(p, "phoenix")) return;

        e.setCancelled(true);
        double cd = Util.d("phoenix_heart.cooldown", 600.0);
        plugin.startCooldown(p, "phoenix", cd);
        p.setHealth(Math.min(p.getMaxHealth(), Util.d("phoenix_heart.rebirth-health", 8.0)));
        p.setFireTicks(0);
        p.setFallDistance(0f);
        Util.give(p, Util.i("phoenix_heart.resistance-seconds", 3) * 20, 1, "DAMAGE_RESISTANCE", "RESISTANCE");

        // Fire Explosion (no block damage): knock back and ignite enemies
        Location c = p.getLocation();
        double radius = Util.d("phoenix_heart.explosion-radius", 5.0);
        int fire = Util.i("phoenix_heart.fire-seconds", 5) * 20;
        for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
            if (!Util.isEnemy(p, en) || en.getLocation().distance(c) > radius) continue;
            LivingEntity le = (LivingEntity) en;
            le.setFireTicks(fire);
            Vector away = le.getLocation().toVector().subtract(c.toVector());
            if (away.lengthSquared() < 1.0E-4) away = new Vector(0, 1, 0);
            le.setVelocity(le.getVelocity().add(away.normalize().multiply(1.2).setY(0.5)));
        }
        Util.fx(c.clone().add(0, 1, 0), 60, radius / 3, 0.8, radius / 3, 0.15, "FLAME");
        Util.fx(c.clone().add(0, 1, 0), 20, 0.6, 0.6, 0.6, 0.1, "LAVA");
        Util.fx(c.clone().add(0, 1, 0), 2, 0.5, 0.5, 0.5, 0.0, "EXPLOSION_LARGE", "EXPLOSION");
        Util.sound(c, "entity.blaze.shoot", 1f, 0.6f);
        Util.sound(c, "entity.generic.explode", 0.8f, 1.2f);
        Util.actionBar(p, "§6Phoenix Heart: §freborn!");

        // fire wings for a second
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t++ > 10) {
                    cancel();
                    return;
                }
                Location l = p.getLocation().add(0, 1.3, 0);
                Vector side = Util.flat(l.getDirection()).crossProduct(new Vector(0, 1, 0)).normalize();
                for (double k = 0.3; k <= 1.4; k += 0.275) {
                    Util.fx(l.clone().add(side.clone().multiply(k)).add(0, k * 0.3, 0), 1, 0, 0, 0, 0, "FLAME");
                    Util.fx(l.clone().add(side.clone().multiply(-k)).add(0, k * 0.3, 0), 1, 0, 0, 0, 0, "FLAME");
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);

        // "ready again" message
        final long ticks = (long) (cd * 20);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player pl = Bukkit.getPlayer(p.getUniqueId());
            if (pl != null) Util.msg(pl, "§6Phoenix Heart is ready again!");
        }, ticks);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        sneakStart.remove(id);
        noFall.remove(id);
        if (granted.remove(id)) {
            if (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) p.setAllowFlight(false);
        }
    }
}
