package ir.snifferland.itemelite;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Bows and crossbows: Lightning Bow, Phantom Crossbow, Voidwalker, Blast Crossbow. */
public final class RangedListener implements Listener {
    private static final String[] VOID_MODES = {"shift", "blackhole", "swap", "mark"};
    private static final String[] VOID_NAMES = {"Void Shift", "Black Hole", "Void Swap", "Void Mark"};
    private static final String[] BLAST_MODES = {"explosive", "incendiary", "cluster"};
    private static final String[] BLAST_NAMES = {"Explosive", "Incendiary", "Cluster"};

    private static final class Tag {
        final String type;
        final UUID owner;
        final String mode;
        final Location origin;
        boolean consumed;

        Tag(String type, UUID owner, String mode, Location origin) {
            this.type = type;
            this.owner = owner;
            this.mode = mode;
            this.origin = origin;
        }
    }

    private static final class Mark {
        final UUID owner;
        final long until;

        Mark(UUID owner, long until) {
            this.owner = owner;
            this.until = until;
        }
    }

    private final ItemElite plugin;
    private final Random rnd = new Random();
    private final Map<UUID, Tag> tags = new HashMap<>();
    private final Map<UUID, Mark> marks = new HashMap<>();
    private final Map<UUID, Long> clickDebounce = new HashMap<>();
    private final Map<UUID, Integer> reloadHits = new HashMap<>();

    public RangedListener(ItemElite plugin) {
        this.plugin = plugin;
    }

    // =====================================================================
    // Mode switching + Arrow Rain (Shift + click)
    // =====================================================================
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        if (!p.isSneaking()) return;
        String id = Items.idOf(p.getInventory().getItemInMainHand());
        if (id == null) return;
        boolean left = e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK;
        long now = System.currentTimeMillis();
        Long last = clickDebounce.get(p.getUniqueId());
        if (last != null && now - last < 200) return;

        switch (id) {
            case Items.LIGHTNING_BOW:
                clickDebounce.put(p.getUniqueId(), now);
                arrowRain(p);
                break;
            case Items.VOIDWALKER:
                if (left) {
                    clickDebounce.put(p.getUniqueId(), now);
                    e.setCancelled(true);
                    cycle(p, VOID_MODES, VOID_NAMES, "§5");
                }
                break;
            case Items.BLAST_CROSSBOW:
                if (left) {
                    clickDebounce.put(p.getUniqueId(), now);
                    e.setCancelled(true);
                    cycle(p, BLAST_MODES, BLAST_NAMES, "§6");
                }
                break;
            default:
                break;
        }
    }

    private String modeOf(ItemStack it, String[] modes) {
        ItemMeta m = it.getItemMeta();
        if (m == null) return modes[0];
        String s = m.getPersistentDataContainer().get(Items.MODE_KEY, PersistentDataType.STRING);
        for (String x : modes) if (x.equals(s)) return x;
        return modes[0];
    }

    private int indexOf(String[] arr, String v) {
        for (int k = 0; k < arr.length; k++) if (arr[k].equals(v)) return k;
        return 0;
    }

    private void cycle(Player p, String[] modes, String[] names, String color) {
        ItemStack it = p.getInventory().getItemInMainHand();
        String cur = modeOf(it, modes);
        String next = modes[(indexOf(modes, cur) + 1) % modes.length];
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(Items.MODE_KEY, PersistentDataType.STRING, next);
        it.setItemMeta(m);
        p.getInventory().setItemInMainHand(it);
        Util.actionBar(p, color + "Mode: §f" + names[indexOf(modes, next)]);
        Util.sound(p.getLocation(), "block.note_block.hat", 1f, 1.5f);
    }

    private void arrowRain(Player p) {
        if (Util.blocked(p.getLocation())) {
            Util.actionBar(p, "§cAbilities are disabled here");
            return;
        }
        double r = Util.d("lightning_bow.rain-radius", 6.0);
        double h = Util.d("lightning_bow.rain-height", 4.0);
        int n = Util.i("lightning_bow.rain-arrows", 3);
        List<Player> targets = new ArrayList<>();
        for (Entity en : p.getNearbyEntities(r, r, r)) {
            if (en instanceof Player && Util.isEnemy(p, en) && en.getLocation().distance(p.getLocation()) <= r) {
                targets.add((Player) en);
            }
        }
        if (targets.isEmpty()) {
            Util.actionBar(p, "§cNo enemy player within " + (int) r + " blocks");
            return;
        }
        if (!plugin.checkCooldown(p, "arrow_rain", "Arrow Rain")) return;
        for (Player t : targets) {
            for (int k = 0; k < n; k++) {
                Location from = t.getEyeLocation().add((rnd.nextDouble() - 0.5) * 0.8, h, (rnd.nextDouble() - 0.5) * 0.8);
                Arrow a = from.getWorld().spawnArrow(from, new Vector(0, -1, 0), 1.8f, 0.5f);
                a.setShooter(p);
                a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                Util.fx(from, 6, 0.2, 0.2, 0.2, 0.01, "END_ROD");
            }
        }
        Util.sound(p.getLocation(), "entity.arrow.shoot", 1f, 0.6f);
        plugin.startCooldown(p, "arrow_rain", Util.d("lightning_bow.rain-cooldown", 3.0));
    }

    // =====================================================================
    // Shooting
    // =====================================================================
    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player) || !(e.getProjectile() instanceof AbstractArrow)) return;
        Player p = (Player) e.getEntity();
        String id = Items.idOf(e.getBow());
        if (id == null) return;
        AbstractArrow arrow = (AbstractArrow) e.getProjectile();
        if (Util.blocked(p.getLocation())) return;

        switch (id) {
            case Items.LIGHTNING_BOW:
                track(arrow, p, "lightning", "");
                Util.sound(p.getLocation(), "block.beacon.activate", 0.6f, 1.6f);
                break;
            case Items.PHANTOM_CROSSBOW:
                if (plugin.checkCooldown(p, "phantom_shot", "Phantom Shot")) {
                    plugin.startCooldown(p, "phantom_shot", Util.d("phantom_crossbow.shot-cooldown", 6.0));
                    track(arrow, p, "phantom", "");
                    Util.sound(p.getLocation(), "entity.phantom.swoop", 1f, 1.2f);
                }
                break;
            case Items.VOIDWALKER:
                voidShoot(p, arrow, e);
                break;
            case Items.BLAST_CROSSBOW:
                blastShoot(p, arrow, e.getBow());
                break;
            default:
                break;
        }
    }

    private void voidShoot(Player p, AbstractArrow arrow, EntityShootBowEvent e) {
        if (e.getForce() < 0.99f) return; // abilities only with a fully drawn bow
        String mode = modeOf(e.getBow(), VOID_MODES);
        String key = "void_" + mode;
        if (!plugin.checkCooldown(p, key, VOID_NAMES[indexOf(VOID_MODES, mode)])) return;
        track(arrow, p, "voidwalker", mode);
        Util.sound(p.getLocation(), "entity.enderman.stare", 0.6f, 1.5f);
    }

    private void blastShoot(Player p, AbstractArrow arrow, ItemStack bow) {
        String mode = modeOf(bow, BLAST_MODES);
        String key = "blast_" + mode;
        if (!plugin.checkCooldown(p, key, BLAST_NAMES[indexOf(BLAST_MODES, mode)])) return; // normal arrow during cooldown
        double cd = Util.d("blast_crossbow." + mode + "-cooldown", 10.0);
        plugin.startCooldown(p, key, cd);
        track(arrow, p, "blast", mode); // Multishot: only the main arrow fires the event, so only it explodes
    }

    // =====================================================================
    // Arrow tracking (trail + cleanup)
    // =====================================================================
    private void track(final AbstractArrow arrow, Player owner, final String type, final String mode) {
        final UUID aid = arrow.getUniqueId();
        tags.put(aid, new Tag(type, owner.getUniqueId(), mode, owner.getLocation().clone()));
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!arrow.isValid() || arrow.isDead() || arrow.isInBlock() || t++ > 200) {
                    tags.remove(aid);
                    cancel();
                    return;
                }
                Location l = arrow.getLocation();
                switch (type) {
                    case "lightning":
                        Util.fx(l, 2, 0.05, 0.05, 0.05, 0.0, "END_ROD");
                        Util.fx(l, 1, 0.1, 0.1, 0.1, 0.0, "ELECTRIC_SPARK");
                        break;
                    case "phantom":
                        Util.dust(l, Color.fromRGB(150, 0, 220), 1.4f, 2);
                        Util.fx(l, 1, 0.05, 0.05, 0.05, 0.0, "PORTAL");
                        break;
                    case "voidwalker":
                        Util.fx(l, 3, 0.1, 0.1, 0.1, 0.3, "PORTAL");
                        break;
                    case "blast":
                        if (mode.equals("incendiary")) Util.fx(l, 3, 0.05, 0.05, 0.05, 0.01, "FLAME");
                        else Util.fx(l, 2, 0.05, 0.05, 0.05, 0.01, "SMOKE_LARGE", "LARGE_SMOKE");
                        break;
                    default:
                        break;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =====================================================================
    // Hits
    // =====================================================================
    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        Tag t = tags.get(e.getEntity().getUniqueId());
        if (t == null || t.consumed || t.type.equals("phantom")) return; // phantom is handled on damage
        Player shooter = Bukkit.getPlayer(t.owner);
        if (shooter == null) {
            tags.remove(e.getEntity().getUniqueId());
            return;
        }
        t.consumed = true; // an explosion only happens once (Piercing)
        tags.remove(e.getEntity().getUniqueId());

        Location loc;
        if (e.getHitEntity() != null) {
            Entity he = e.getHitEntity();
            loc = he.getLocation().add(0, he.getHeight() / 2, 0);
        } else {
            loc = e.getEntity().getLocation();
        }
        if (Util.blocked(loc)) return;

        switch (t.type) {
            case "lightning":
                lightning(shooter, t, loc);
                break;
            case "voidwalker":
                voidHit(shooter, t, e, loc);
                break;
            case "blast":
                blastHit(shooter, t, loc);
                break;
            default:
                break;
        }
    }

    // ---------------- Lightning Bow ----------------
    private void lightning(Player shooter, Tag t, Location loc) {
        double range = Util.d("lightning_bow.range", 20.0);
        if (t.origin.getWorld() != loc.getWorld() || t.origin.distance(loc) > range) return;
        World w = loc.getWorld();
        w.strikeLightningEffect(loc);
        double dmg = Util.d("lightning_bow.lightning-damage", 4.0);
        for (Entity en : w.getNearbyEntities(loc, 2.5, 2.5, 2.5)) {
            if (Util.isEnemy(shooter, en)) ((LivingEntity) en).damage(dmg, shooter);
        }
        Util.fx(loc, 25, 0.5, 0.5, 0.5, 0.2, "ELECTRIC_SPARK");
    }

    // ---------------- Voidwalker ----------------
    private void voidHit(Player p, Tag t, ProjectileHitEvent e, Location hitLoc) {
        switch (t.mode) {
            case "shift":
                voidShift(p, e, hitLoc);
                break;
            case "blackhole":
                blackHole(p, hitLoc);
                break;
            case "swap":
                voidSwap(p, e);
                break;
            case "mark":
                voidMark(p, e);
                break;
            default:
                break;
        }
    }

    private void voidShift(Player p, ProjectileHitEvent e, Location hitLoc) {
        Location dest;
        Block hb = e.getHitBlock();
        if (hb != null) {
            BlockFace f = e.getHitBlockFace();
            Block b = f != null ? hb.getRelative(f) : hb;
            dest = b.getLocation().add(0.5, 0, 0.5);
        } else {
            dest = hitLoc.clone();
            dest.setY(Math.floor(dest.getY()));
        }
        World w = dest.getWorld();
        if (w == null) return;
        double range = Util.d("voidwalker.shift-range", 50.0);
        if (p.getWorld() != w || p.getLocation().distance(dest) > range) {
            Util.actionBar(p, "§cTarget is too far (max " + (int) range + " blocks)");
            return;
        }
        long lock = (long) (Util.d("voidwalker.pvp-lock", 5.0) * 1000);
        if (plugin.msSincePvpHit(p) < lock) {
            Util.actionBar(p, "§cTeleport is locked after being hit");
            return;
        }
        if (!dest.getBlock().isPassable() || !dest.clone().add(0, 1, 0).getBlock().isPassable()) {
            Util.actionBar(p, "§cCannot teleport inside blocks");
            return;
        }
        if (!w.getWorldBorder().isInside(dest)) {
            Util.actionBar(p, "§cOutside the world border");
            return;
        }
        if (Util.groundDistance(dest.clone().add(0, 0.5, 0)) < 0) {
            Util.actionBar(p, "§cCannot teleport over the void");
            return;
        }
        if (Util.blocked(dest)) {
            Util.actionBar(p, "§cAbilities are disabled there");
            return;
        }
        Location from = p.getLocation();
        dest.setYaw(from.getYaw());
        dest.setPitch(from.getPitch());
        Util.fx(from.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.5, "PORTAL");
        p.teleport(dest);
        p.setFallDistance(0f);
        Util.fx(dest.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.5, "PORTAL");
        Util.sound(dest, "entity.enderman.teleport", 1f, 1f);
        plugin.startCooldown(p, "void_shift", Util.d("voidwalker.shift-cooldown", 15.0));
    }

    private void blackHole(final Player p, final Location center) {
        plugin.startCooldown(p, "void_blackhole", Util.d("voidwalker.blackhole-cooldown", 30.0));
        final double radius = Util.d("voidwalker.blackhole-radius", 5.0);
        final int total = Util.i("voidwalker.blackhole-duration", 3) * 20;
        Util.sound(center, "entity.enderman.teleport", 1f, 0.5f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= total) {
                    cancel();
                    return;
                }
                t += 2;
                Util.ring(center, radius, 20, Color.fromRGB(110, 0, 180), 1.5f);
                Util.fx(center, 6, 0.4, 0.4, 0.4, 0.3, "PORTAL");
                for (Entity en : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                    if (!Util.isEnemy(p, en)) continue; // never pulls teammates or the shooter
                    LivingEntity le = (LivingEntity) en;
                    Vector pull = center.toVector().subtract(le.getLocation().toVector());
                    if (pull.lengthSquared() < 0.25) continue;
                    le.setVelocity(pull.normalize().multiply(0.4).setY(0.05));
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void voidSwap(Player p, ProjectileHitEvent e) {
        Entity he = e.getHitEntity();
        if (he == null || !Util.isEnemy(p, he)) {
            Util.actionBar(p, "§cVoid Swap needs a target");
            return;
        }
        long lock = (long) (Util.d("voidwalker.pvp-lock", 5.0) * 1000);
        if (plugin.msSincePvpHit(p) < lock) {
            Util.actionBar(p, "§cTeleport is locked after being hit");
            return;
        }
        LivingEntity target = (LivingEntity) he;
        Location a = p.getLocation();
        Location b = target.getLocation();
        Util.fx(a.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.5, "PORTAL");
        Util.fx(b.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.5, "PORTAL");
        target.teleport(a);
        p.teleport(b);
        Util.sound(a, "entity.enderman.teleport", 1f, 1f);
        Util.sound(b, "entity.enderman.teleport", 1f, 1f);
        plugin.startCooldown(p, "void_swap", Util.d("voidwalker.swap-cooldown", 25.0));
    }

    private void voidMark(Player p, ProjectileHitEvent e) {
        Entity he = e.getHitEntity();
        if (he == null || !Util.isEnemy(p, he)) {
            Util.actionBar(p, "§cVoid Mark needs a target");
            return;
        }
        LivingEntity target = (LivingEntity) he;
        int secs = Util.i("voidwalker.mark-seconds", 6);
        Util.give(target, secs * 20, 0, "GLOWING");
        marks.put(target.getUniqueId(), new Mark(p.getUniqueId(), System.currentTimeMillis() + secs * 1000L));
        Util.fx(target.getLocation().add(0, 1, 0), 25, 0.4, 0.7, 0.4, 0.3, "PORTAL");
        Util.sound(target.getLocation(), "block.beacon.activate", 1f, 0.5f);
        plugin.startCooldown(p, "void_mark", Util.d("voidwalker.mark-cooldown", 20.0));
    }

    // ---------------- Blast Crossbow ----------------
    private void blastHit(final Player shooter, Tag t, final Location loc) {
        final String mode = t.mode;
        switch (mode) {
            case "explosive":
                blast(shooter, loc, Util.d("blast_crossbow.explosive-radius", 4.0),
                        Util.d("blast_crossbow.explosive-damage", 8.0), 0);
                break;
            case "incendiary":
                blast(shooter, loc, Util.d("blast_crossbow.incendiary-radius", 3.0), 0.0,
                        Util.i("blast_crossbow.incendiary-fire-seconds", 4) * 20);
                break;
            case "cluster": {
                final double r = Util.d("blast_crossbow.cluster-radius", 2.0);
                final double d = Util.d("blast_crossbow.cluster-damage", 3.0);
                final double[][] offs = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}};
                for (int k = 0; k < offs.length; k++) {
                    final Location at = loc.clone().add(offs[k][0], 0, offs[k][1]);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> blast(shooter, at, r, d, 0), 5L * k);
                }
                blast(shooter, loc, r, d, 0);
                break;
            }
            default:
                break;
        }
    }

    /** Fake explosion: particles, sound, damage and knockback with distance falloff; never breaks blocks. */
    private void blast(Player shooter, Location c, double radius, double maxDmg, int fireTicks) {
        World w = c.getWorld();
        if (w == null) return;
        Util.fx(c, 1, 0, 0, 0, 0, "EXPLOSION_LARGE", "EXPLOSION");
        Util.fx(c, 20, radius / 3, radius / 3, radius / 3, 0.05, "SMOKE_LARGE", "LARGE_SMOKE");
        if (fireTicks > 0) Util.fx(c, 40, radius / 2, 0.5, radius / 2, 0.05, "FLAME");
        Util.sound(c, "entity.generic.explode", 1f, 1f);
        for (Entity en : w.getNearbyEntities(c, radius, radius, radius)) {
            if (!(en instanceof LivingEntity) || en instanceof ArmorStand) continue;
            LivingEntity le = (LivingEntity) en;
            boolean self = le.equals(shooter);
            if (!self && !Util.isEnemy(shooter, le)) continue; // teammates take nothing
            double dist = le.getLocation().add(0, le.getHeight() / 2, 0).distance(c);
            if (dist > radius) continue;
            double falloff = 1.0 - dist / radius;
            if (fireTicks > 0 && !self) le.setFireTicks(fireTicks);
            double dmg = maxDmg * falloff * (self ? 0.5 : 1.0);
            if (dmg > 0.1) {
                if (self) le.damage(dmg);
                else le.damage(dmg, shooter);
            }
            if (maxDmg > 0) {
                Vector kb = le.getLocation().toVector().subtract(c.toVector());
                if (kb.lengthSquared() < 1.0E-4) kb = new Vector(0, 1, 0);
                kb.normalize().multiply(0.2 + 0.6 * falloff).setY(0.35);
                le.setVelocity(le.getVelocity().add(kb));
            }
        }
    }

    // =====================================================================
    // Damage hooks: Phantom Crossbow arrows and Void Mark bonus
    // =====================================================================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Player att = Util.attackerPlayer(e.getDamager());
        if (att != null) {
            Mark m = marks.get(e.getEntity().getUniqueId());
            if (m != null) {
                if (System.currentTimeMillis() > m.until) marks.remove(e.getEntity().getUniqueId());
                else if (m.owner.equals(att.getUniqueId())) {
                    e.setDamage(e.getDamage() * Util.d("voidwalker.mark-bonus", 1.15));
                }
            }
        }

        if (!(e.getDamager() instanceof AbstractArrow) || !(e.getEntity() instanceof LivingEntity)) return;
        Tag t = tags.get(e.getDamager().getUniqueId());
        if (t == null || t.consumed || !t.type.equals("phantom")) return;
        Player shooter = Bukkit.getPlayer(t.owner);
        LivingEntity v = (LivingEntity) e.getEntity();
        if (shooter == null || !Util.isEnemy(shooter, v)) return;
        t.consumed = true;
        tags.remove(e.getDamager().getUniqueId());

        // Phantom Shot: +2 hearts and purple particles
        e.setDamage(e.getDamage() + Util.d("phantom_crossbow.extra-damage", 4.0));
        Location c = v.getLocation().add(0, 1, 0);
        Util.dust(c, Color.fromRGB(150, 0, 220), 1.8f, 15);
        Util.fx(c, 12, 0.4, 0.5, 0.4, 0.05, "WITCH", "SPELL_WITCH");

        // Shadow Mark: Glowing
        if (plugin.ready(shooter, "shadow_mark")) {
            Util.give(v, Util.i("phantom_crossbow.mark-seconds", 4) * 20, 0, "GLOWING");
            plugin.startCooldown(shooter, "shadow_mark", Util.d("phantom_crossbow.mark-cooldown", 10.0));
        }

        // Phantom Reload: every N successful hits -> special arrow
        int need = Util.i("phantom_crossbow.reload-hits", 5);
        int hits = reloadHits.merge(shooter.getUniqueId(), 1, Integer::sum);
        if (hits >= need) {
            reloadHits.put(shooter.getUniqueId(), 0);
            Map<Integer, ItemStack> left = shooter.getInventory().addItem(Items.phantomArrow());
            for (ItemStack rest : left.values()) shooter.getWorld().dropItemNaturally(shooter.getLocation(), rest);
            Util.actionBar(shooter, "§5Phantom Reload: §fyou received a special arrow");
            Util.sound(shooter.getLocation(), "entity.experience_orb.pickup", 1f, 0.6f);
        }
    }
}
