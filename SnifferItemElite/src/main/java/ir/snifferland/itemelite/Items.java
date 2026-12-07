package ir.snifferland.itemelite;

import net.kyori.adventure.text.Component;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Banner;
import org.bukkit.block.BlockState;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Item ids, item factory and lookup. Every custom item carries its id in its PersistentDataContainer. */
public final class Items {
    private Items() {
    }

    public static final String PHANTOM_REAPER = "phantom_reaper";
    public static final String LIGHTNING_BOW = "lightning_bow";
    public static final String BLOOD_REAPER = "blood_reaper";
    public static final String VOID_CRUSHER = "void_crusher";
    public static final String TOXIC_GUARDIAN = "toxic_guardian";
    public static final String PHANTOM_CROSSBOW = "phantom_crossbow";
    public static final String FROSTBITE = "frostbite";
    public static final String WINDRUNNER = "windrunner";
    public static final String VOIDWALKER = "voidwalker";
    public static final String PHOENIX_HEART = "phoenix_heart";
    public static final String SHADOW_DAGGER = "shadow_dagger";
    public static final String BLAST_CROSSBOW = "blast_crossbow";
    public static final String MJOLNIR = "mjolnir";
    public static final String MJOLNIR_OP = "mjolnir_op";
    public static final String CRYING_NORMAL = "crying_normal";
    public static final String CRYING_RARE = "crying_rare";
    public static final String CRYING_EPIC = "crying_epic";
    public static final String CRYING_LEGENDARY = "crying_legendary";

    public static NamespacedKey ID_KEY;
    public static NamespacedKey MODE_KEY;

    /** normalized command name -> id */
    private static final Map<String, String> NAMES = new LinkedHashMap<>();
    /** names shown in tab completion */
    public static final List<String> TAB_NAMES = new ArrayList<>();

    static void init(ItemElite plugin) {
        ID_KEY = new NamespacedKey(plugin, "item_id");
        MODE_KEY = new NamespacedKey(plugin, "mode");
        reg("PhantomReaper", PHANTOM_REAPER, "phantom");
        reg("LightningBow", LIGHTNING_BOW);
        reg("BloodReaper", BLOOD_REAPER);
        reg("VoidCrusher", VOID_CRUSHER);
        reg("ToxicGuardian", TOXIC_GUARDIAN);
        reg("PhantomCrossbow", PHANTOM_CROSSBOW);
        reg("Frostbite", FROSTBITE);
        reg("Windrunner", WINDRUNNER);
        reg("Voidwalker", VOIDWALKER);
        reg("PhoenixHeart", PHOENIX_HEART);
        reg("ShadowDagger", SHADOW_DAGGER);
        reg("BlastCrossbow", BLAST_CROSSBOW);
        reg("Mjolnir", MJOLNIR);
        reg("MjolnirOP", MJOLNIR_OP);
        reg("Crying", CRYING_NORMAL, "cryingnormal");
        reg("CryingRare", CRYING_RARE);
        reg("CryingEpic", CRYING_EPIC);
        reg("CryingLegendary", CRYING_LEGENDARY);
    }

    private static void reg(String name, String id, String... aliases) {
        NAMES.put(norm(name), id);
        for (String a : aliases) NAMES.put(norm(a), id);
        TAB_NAMES.add(name);
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    /** Resolve what the admin typed (any case, with or without _ and -) to an item id, or null. */
    public static String resolve(String typed) {
        return NAMES.get(norm(typed));
    }

    // ---------- identification ----------
    public static String idOf(ItemStack it) {
        if (it == null || it.getType() == Material.AIR || !it.hasItemMeta()) return null;
        ItemMeta m = it.getItemMeta();
        if (m == null) return null;
        return m.getPersistentDataContainer().get(ID_KEY, PersistentDataType.STRING);
    }

    public static boolean is(ItemStack it, String id) {
        return id.equals(idOf(it));
    }

    // ---------- creation ----------
    public static ItemStack create(String id) {
        switch (id) {
            case PHANTOM_REAPER:
                return base(Material.NETHERITE_SWORD, id, "§5Phantom Reaper", true, true,
                        "§8Phantom Sword", "§7Rarity: §6LEGENDARY");
            case LIGHTNING_BOW:
                return base(Material.BOW, id, "§e§lLightning Bow", false, true,
                        "§7Rarity: §5EPIC");
            case BLOOD_REAPER:
                return base(Material.NETHERITE_HOE, id, "§c§lBlood Reaper", true, true,
                        "§8Bloody Scythe", "§7Rarity: §5EPIC");
            case VOID_CRUSHER:
                return base(Material.CROSSBOW, id, "§5§lVoid Crusher", true, true,
                        "§8Void Destroyer", "§7Rarity: §6LEGENDARY");
            case TOXIC_GUARDIAN:
                return toxicGuardian(id);
            case PHANTOM_CROSSBOW:
                return base(Material.CROSSBOW, id, "§5§lPhantom Crossbow", true, true,
                        "§8Phantom Crossbow", "§7Rarity: §6LEGENDARY");
            case FROSTBITE:
                return base(Material.DIAMOND_SWORD, id, "§b§lFrostbite", false, true,
                        "§8Ice Sword", "§7Rarity: §5EPIC");
            case WINDRUNNER:
                return base(Material.DIAMOND_BOOTS, id, "§b§lWindrunner", false, true,
                        "§8Wind Boots", "§7Rarity: §5EPIC");
            case VOIDWALKER:
                return base(Material.BOW, id, "§5§lVoidwalker", false, true,
                        "§8Void Bow", "§7Rarity: §6LEGENDARY");
            case PHOENIX_HEART:
                return base(Material.NETHERITE_CHESTPLATE, id, "§6§lPhoenix Heart", false, true,
                        "§8Phoenix Chestplate", "§7Rarity: §dMYTHIC");
            case SHADOW_DAGGER:
                return base(Material.IRON_SWORD, id, "§8§lShadow Dagger", false, true,
                        "§8Shadow Dagger", "§7Rarity: §5EPIC");
            case BLAST_CROSSBOW:
                return base(Material.CROSSBOW, id, "§6§lBlast Crossbow", false, true,
                        "§8Explosive Crossbow", "§7Rarity: §5EPIC");
            case MJOLNIR:
                return base(Material.NETHERITE_AXE, id, "§6§lMjolnir", true, true,
                        "§8Thor's Hammer", "§7Rarity: §6LEGENDARY");
            case MJOLNIR_OP:
                return base(Material.NETHERITE_AXE, id, "§b§lMjolnir OP", true, true,
                        "§8Thor's Hammer", "§7Rarity: §bOP");
            case CRYING_NORMAL:
                return crying(id, "normal", "Normal", "§7", 12.32);
            case CRYING_RARE:
                return crying(id, "rare", "Rare", "§9", 14.5);
            case CRYING_EPIC:
                return crying(id, "epic", "Epic", "§5", 16.32);
            case CRYING_LEGENDARY:
                return crying(id, "legendary", "Legendary", "§6", 20.78);
            default:
                return null;
        }
    }

    public static ItemStack phantomArrow() {
        ItemStack it = new ItemStack(Material.SPECTRAL_ARROW);
        ItemMeta m = it.getItemMeta();
        m.displayName(Util.text("§5Phantom Arrow"));
        List<Component> lore = new ArrayList<>();
        lore.add(Util.text("§7Reward from Phantom Reload"));
        m.lore(lore);
        it.setItemMeta(m);
        return it;
    }

    private static ItemStack crying(String id, String tier, String label, String color, double def) {
        double dmg = Util.d("crying.damage." + tier, def);
        return base(Material.NETHERITE_SWORD, id, color + "§lCrying Sword §8[" + color + label + "§8]", false, true,
                "§7Rarity: " + color + label.toUpperCase(Locale.ROOT), "",
                "§7Damage: §c" + dmg);
    }

    private static ItemStack toxicGuardian(String id) {
        ItemStack it = base(Material.SHIELD, id, "§2§lToxic Guardian", false, true,
                "§8Toxic Guardian Shield", "§7Rarity: §6LEGENDARY");
        ItemMeta meta = it.getItemMeta();
        // custom banner on the shield (best effort, differs between versions)
        try {
            if (meta instanceof BlockStateMeta) {
                BlockStateMeta bsm = (BlockStateMeta) meta;
                BlockState st = bsm.getBlockState();
                if (st instanceof Banner) {
                    Banner b = (Banner) st;
                    b.addPattern(new Pattern(DyeColor.GREEN, PatternType.BORDER));
                    b.addPattern(new Pattern(DyeColor.BLACK, PatternType.SKULL));
                    bsm.setBlockState(b);
                }
            }
        } catch (Throwable ignored) {
        }
        // 1600 durability (needs 1.20.5+ max-damage component)
        try {
            Method m = org.bukkit.inventory.meta.Damageable.class.getMethod("setMaxDamage", Integer.class);
            m.invoke(meta, Util.i("toxic_guardian.durability", 1600));
        } catch (Throwable ignored) {
        }
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack base(Material mat, String id, String name, boolean unbreakable, boolean glint, String... lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Util.text(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(Util.text(s));
        meta.lore(l);
        meta.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, id);
        if (unbreakable) {
            meta.setUnbreakable(true);
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        }
        if (glint) glint(meta);
        it.setItemMeta(meta);
        return it;
    }

    /** Glint without real enchantments on 1.20.5+, hidden dummy enchantment on older versions. */
    private static void glint(ItemMeta meta) {
        try {
            Method m = ItemMeta.class.getMethod("setEnchantmentGlintOverride", Boolean.class);
            m.invoke(meta, Boolean.TRUE);
            return;
        } catch (Throwable ignored) {
        }
        Enchantment en = Util.ench(RulesListener.GLINT_FALLBACK);
        if (en != null) {
            meta.addEnchant(en, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
    }
}
