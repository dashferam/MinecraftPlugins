package ir.snifferland.itemelite;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/** Shared helpers. Everything that changed names between Minecraft 1.20 and 1.21 is resolved by name at runtime. */
public final class Util {
    private Util() {
    }

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    // ---------- text ----------
    public static Component text(String s) {
        return LEGACY.deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    public static void actionBar(Player p, String s) {
        p.sendActionBar(LEGACY.deserialize(s));
    }

    public static void msg(Player p, String s) {
        p.sendMessage(LEGACY.deserialize("§8[§6ItemElite§8] §r" + s));
    }

    // ---------- config ----------
    public static double d(String path, double def) {
        return ItemElite.get().getConfig().getDouble(path, def);
    }

    public static int i(String path, int def) {
        return ItemElite.get().getConfig().getInt(path, def);
    }

    // ---------- particles / sounds ----------
    private static final Map<String, Particle> PCACHE = new HashMap<>();

    public static Particle particle(String... names) {
        String key = names[0];
        if (PCACHE.containsKey(key)) return PCACHE.get(key);
        Particle found = null;
        for (String n : names) {
            try {
                found = Particle.valueOf(n);
                break;
            } catch (Throwable ignored) {
            }
        }
        PCACHE.put(key, found);
        return found;
    }

    public static void fx(Location l, int count, double dx, double dy, double dz, double speed, String... names) {
        Particle p = particle(names);
        if (p == null || l.getWorld() == null) return;
        try {
            l.getWorld().spawnParticle(p, l, count, dx, dy, dz, speed);
        } catch (Throwable ignored) {
        }
    }

    public static void dust(Location l, Color c, float size, int count) {
        Particle p = particle("DUST", "REDSTONE");
        if (p == null || l.getWorld() == null) return;
        try {
            l.getWorld().spawnParticle(p, l, count, 0.15, 0.15, 0.15, 0, new Particle.DustOptions(c, size));
        } catch (Throwable ignored) {
        }
    }

    public static void sound(Location l, String key, float vol, float pitch) {
        if (l.getWorld() != null) l.getWorld().playSound(l, key, vol, pitch);
    }

    // ---------- potion effects ----------
    private static final Map<String, PotionEffectType> ECACHE = new HashMap<>();

    public static PotionEffectType effect(String... names) {
        String key = names[0];
        if (ECACHE.containsKey(key)) return ECACHE.get(key);
        PotionEffectType found = null;
        for (String n : names) {
            try {
                Method m = PotionEffectType.class.getMethod("getByName", String.class);
                Object o = m.invoke(null, n);
                if (o != null) {
                    found = (PotionEffectType) o;
                    break;
                }
            } catch (Throwable ignored) {
            }
        }
        ECACHE.put(key, found);
        return found;
    }

    /** Visible effect (particles + icon). Names are tried in order (legacy and modern). */
    public static void give(LivingEntity e, int ticks, int amp, String... names) {
        PotionEffectType t = effect(names);
        if (t != null) e.addPotionEffect(new PotionEffect(t, ticks, amp, false, true, true));
    }

    /** Silent effect for passives. */
    public static void giveQuiet(LivingEntity e, int ticks, int amp, String... names) {
        PotionEffectType t = effect(names);
        if (t != null) e.addPotionEffect(new PotionEffect(t, ticks, amp, true, false, false));
    }

    public static void remove(LivingEntity e, String... names) {
        PotionEffectType t = effect(names);
        if (t != null) e.removePotionEffect(t);
    }

    // ---------- enchantments ----------
    public static Enchantment ench(String key) {
        try {
            Method m = Enchantment.class.getMethod("getByKey", NamespacedKey.class);
            return (Enchantment) m.invoke(null, NamespacedKey.minecraft(key));
        } catch (Throwable t) {
            return null;
        }
    }

    public static String keyOf(Enchantment e) {
        return ((Keyed) e).getKey().getKey();
    }

    // ---------- players / teams ----------
    public static boolean sameTeam(Player a, Player b) {
        try {
            Team ta = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(a.getName());
            Team tb = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(b.getName());
            return ta != null && tb != null && ta.getName().equals(tb.getName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Who should my abilities hurt: other players (not teammates, not creative/spectator) and hostile mobs. */
    public static boolean isEnemy(Player src, Entity e) {
        if (!(e instanceof LivingEntity) || e.equals(src) || e instanceof ArmorStand) return false;
        if (e instanceof Player) {
            Player p = (Player) e;
            if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE) return false;
            return !sameTeam(src, p);
        }
        return e instanceof Monster;
    }

    public static Player attackerPlayer(Entity damager) {
        if (damager instanceof Player) return (Player) damager;
        if (damager instanceof Projectile) {
            ProjectileSource s = ((Projectile) damager).getShooter();
            if (s instanceof Player) return (Player) s;
        }
        return null;
    }

    // ---------- zones ----------
    /** True when abilities must not work at this location (disabled world or configured safe zone). */
    public static boolean blocked(Location l) {
        World w = l.getWorld();
        if (w == null) return false;
        FileConfiguration c = ItemElite.get().getConfig();
        if (c.getStringList("disabled-worlds").contains(w.getName())) return true;
        for (String s : c.getStringList("safe-zones")) {
            String[] p = s.split(",");
            if (p.length != 7 || !p[0].trim().equals(w.getName())) continue;
            try {
                double x1 = Double.parseDouble(p[1].trim()), y1 = Double.parseDouble(p[2].trim()), z1 = Double.parseDouble(p[3].trim());
                double x2 = Double.parseDouble(p[4].trim()), y2 = Double.parseDouble(p[5].trim()), z2 = Double.parseDouble(p[6].trim());
                if (l.getX() >= Math.min(x1, x2) && l.getX() <= Math.max(x1, x2)
                        && l.getY() >= Math.min(y1, y2) && l.getY() <= Math.max(y1, y2)
                        && l.getZ() >= Math.min(z1, z2) && l.getZ() <= Math.max(z1, z2)) return true;
            } catch (NumberFormatException ignored) {
            }
        }
        return false;
    }

    // ---------- locations ----------
    public static boolean isSafe(Location l) {
        World w = l.getWorld();
        if (w == null || !w.getWorldBorder().isInside(l)) return false;
        Block feet = l.getBlock();
        Block head = feet.getRelative(0, 1, 0);
        Block below = feet.getRelative(0, -1, 0);
        if (!feet.isPassable() || !head.isPassable() || feet.isLiquid() || head.isLiquid()) return false;
        if (below.isPassable() || below.isLiquid()) return false;
        Material bm = below.getType();
        if (bm == Material.MAGMA_BLOCK || bm == Material.CACTUS || bm == Material.CAMPFIRE || bm == Material.SOUL_CAMPFIRE) return false;
        Material fm = feet.getType();
        return fm != Material.FIRE && fm != Material.SOUL_FIRE && fm != Material.LAVA
                && fm != Material.SWEET_BERRY_BUSH && fm != Material.WITHER_ROSE;
    }

    public static Location safeSpot(Location base) {
        for (int dy : new int[]{0, 1, -1, 2}) {
            Location c = base.clone().add(0, dy, 0);
            if (isSafe(c)) return c;
        }
        return null;
    }

    /** Distance to the ground below, or -1 when there is no ground (void). */
    public static double groundDistance(Location l) {
        if (l.getWorld() == null) return -1;
        RayTraceResult r = l.getWorld().rayTraceBlocks(l, new Vector(0, -1, 0), 128, FluidCollisionMode.NEVER, true);
        if (r == null) return -1;
        return l.getY() - r.getHitPosition().getY();
    }

    public static boolean inLiquid(Player p) {
        return p.getLocation().getBlock().isLiquid() || p.getEyeLocation().getBlock().isLiquid();
    }

    public static Vector flat(Vector v) {
        Vector f = v.clone().setY(0);
        if (f.lengthSquared() < 1.0E-6) return new Vector(0, 0, 0);
        return f.normalize();
    }

    public static void ring(Location c, double radius, int points, Color color, float size) {
        for (int k = 0; k < points; k++) {
            double a = 2 * Math.PI * k / points;
            dust(c.clone().add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius), color, size, 1);
        }
    }
}
