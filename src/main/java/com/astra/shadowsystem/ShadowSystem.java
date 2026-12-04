package com.astra.shadowsystem;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public final class ShadowSystem extends JavaPlugin implements Listener {
    private final Map<UUID, Data> data = new HashMap<>();
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Map<UUID, Set<UUID>> active = new HashMap<>();
    private NamespacedKey shadowKey;

    @Override public void onEnable() {
        saveDefaultConfig();
        shadowKey = new NamespacedKey(this, "shadow_owner");
        loadData();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("ShadowSystem enabled.");
    }

    @Override public void onDisable() { saveData(); removeAllShadows(); }

    private Data get(Player p) { return data.computeIfAbsent(p.getUniqueId(), id -> new Data()); }

    private void loadData() {
        var section = getConfig().getConfigurationSection("players");
        if (section == null) return;
        for (String id : section.getKeys(false)) try {
            String path = "players." + id + ".";
            Data d = new Data();
            d.level=getConfig().getInt(path+"level",1); d.xp=getConfig().getInt(path+"xp",0);
            d.points=getConfig().getInt(path+"points",0); d.str=getConfig().getInt(path+"str",0);
            d.agi=getConfig().getInt(path+"agi",0); d.vit=getConfig().getInt(path+"vit",0);
            d.intel=getConfig().getInt(path+"intel",0); d.sense=getConfig().getInt(path+"sense",0);
            d.shadows=getConfig().getInt(path+"shadows",0); data.put(UUID.fromString(id),d);
        } catch (IllegalArgumentException ex) { getLogger().warning("Invalid player UUID: "+id); }
    }

    private void saveData() {
        getConfig().set("players", null);
        data.forEach((uuid,d) -> {
            String p="players."+uuid+".";
            getConfig().set(p+"level",d.level); getConfig().set(p+"xp",d.xp);
            getConfig().set(p+"points",d.points); getConfig().set(p+"str",d.str);
            getConfig().set(p+"agi",d.agi); getConfig().set(p+"vit",d.vit);
            getConfig().set(p+"intel",d.intel); getConfig().set(p+"sense",d.sense);
            getConfig().set(p+"shadows",d.shadows);
        });
        saveConfig();
    }

    @EventHandler public void join(PlayerJoinEvent e) { get(e.getPlayer()); applyStats(e.getPlayer()); saveData(); }
    @EventHandler public void quit(PlayerQuitEvent e) {
        saveData();
        Set<UUID> ids=active.remove(e.getPlayer().getUniqueId());
        if(ids!=null) ids.forEach(id->{Entity entity=Bukkit.getEntity(id); if(entity!=null) entity.remove();});
    }

    private void applyStats(Player p) {
        Data d=get(p);
        p.setWalkSpeed(Math.min(.4f,.2f+d.agi*(float)getConfig().getDouble("stats.agility-walk-speed-per-point",.002)));
        var hp=p.getAttribute(Attribute.MAX_HEALTH);
        if(hp!=null) { hp.setBaseValue(Math.min(40,20+d.vit*getConfig().getDouble("stats.vitality-health-per-point",1))); if(p.getHealth()>hp.getValue()) p.setHealth(hp.getValue()); }
    }

    @EventHandler public void mobKill(EntityDeathEvent e) {
        Player p=e.getEntity().getKiller();
        if(p==null || !(e.getEntity() instanceof Monster)) return;
        Data d=get(p);
        int xp=Math.max(1,getConfig().getInt("xp.base-per-kill",18)+d.intel);
        d.xp+=xp; p.sendMessage(msg("SYSTEM"," +"+xp+" XP",NamedTextColor.GREEN));
        while(d.xp>=required(d.level)) {
            d.xp-=required(d.level); d.level++;
            int points=getConfig().getInt("stats.points-per-level",3); d.points+=points;
            p.sendMessage(Component.text("SYSTEM NOTIFICATION",NamedTextColor.LIGHT_PURPLE));
            p.sendMessage(Component.text("LEVEL UP! You are now Level "+d.level+".",NamedTextColor.GOLD));
            p.sendMessage(Component.text("You received "+points+" stat points.",NamedTextColor.GREEN));
            p.playSound(p.getLocation(),Sound.UI_TOAST_CHALLENGE_COMPLETE,1,1);
        }
        int max=getConfig().getInt("xp.max-shadows",10);
        if(d.shadows<max && new Random().nextInt(100)<getConfig().getInt("xp.shadow-extraction-chance-percent",15)) {
            d.shadows++; p.sendMessage(msg("ARISE"," A shadow joined your army ("+d.shadows+"/"+max+").",NamedTextColor.DARK_PURPLE));
            p.playSound(p.getLocation(),Sound.ENTITY_WITHER_AMBIENT,.6f,1.4f);
        }
        saveData();
    }

    private int required(int level) { return getConfig().getInt("xp.level-base",100)+Math.max(0,level-1)*getConfig().getInt("xp.level-step",50); }

    @EventHandler public void damage(EntityDamageByEntityEvent e) {
        Player attacker=null;
        if(e.getDamager() instanceof Player p) attacker=p;
        else if(e.getDamager() instanceof Projectile projectile) {
            ProjectileSource source=projectile.getShooter(); if(source instanceof Player p) attacker=p;
        }
        if(attacker!=null) e.setDamage(e.getDamage()*(1+get(attacker).str*getConfig().getDouble("combat.strength-damage-percent-per-point",2)/100));
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if(!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if(!p.hasPermission("shadowsystem.use")) { p.sendMessage(msg("SYSTEM"," Permission denied.",NamedTextColor.RED)); return true; }
        if(cmd.getName().equalsIgnoreCase("system")) openMenu(p);
        else if(cmd.getName().equalsIgnoreCase("status")) showStatus(p);
        return true;
    }

    private void showStatus(Player p) {
        Data d=get(p);
        p.sendMessage(Component.text("══════ HUNTER STATUS ══════",NamedTextColor.DARK_PURPLE));
        p.sendMessage(Component.text("Level "+d.level+" | XP "+d.xp+"/"+required(d.level)+" | Points "+d.points,NamedTextColor.AQUA));
        p.sendMessage(Component.text("STR "+d.str+"  AGI "+d.agi+"  VIT "+d.vit,NamedTextColor.WHITE));
        p.sendMessage(Component.text("INT "+d.intel+"  SENSE "+d.sense+"  SHADOWS "+d.shadows,NamedTextColor.LIGHT_PURPLE));
    }

    private void openMenu(Player p) {
        Data d=get(p); MenuHolder holder=new MenuHolder();
        Inventory inv=Bukkit.createInventory(holder,27,Component.text("THE SYSTEM",NamedTextColor.DARK_PURPLE));
        holder.inv=inv;
        ItemStack pane=item(Material.BLACK_STAINED_GLASS_PANE," ");
        for(int i=0;i<27;i++) inv.setItem(i,pane);
        inv.setItem(4,item(Material.NETHER_STAR,"§d§lPLAYER STATUS","§7Level: §f"+d.level,"§7XP: §f"+d.xp+"/"+required(d.level),"§7Unspent points: §e"+d.points,"§7Shadow soldiers: §5"+d.shadows));
        inv.setItem(10,stat(Material.IRON_SWORD,"§c§lSTRENGTH",d.str,"Melee damage"));
        inv.setItem(11,stat(Material.FEATHER,"§b§lAGILITY",d.agi,"Movement speed"));
        inv.setItem(12,stat(Material.GOLDEN_APPLE,"§a§lVITALITY",d.vit,"Maximum health"));
        inv.setItem(13,stat(Material.ENCHANTED_BOOK,"§d§lINTELLIGENCE",d.intel,"Bonus XP per kill"));
        inv.setItem(14,stat(Material.SPYGLASS,"§e§lSENSE",d.sense,"Reserved for future abilities"));
        inv.setItem(19,item(Material.POTION,"§b§lSHADOW STEP","§7Speed boost for 6 seconds","§eClick to activate"));
        inv.setItem(21,item(Material.BEACON,"§5§lMONARCH'S PRESENCE","§7Strength boost for 10 seconds","§eClick to activate"));
        inv.setItem(23,item(Material.WITHER_SKELETON_SKULL,"§8§lARISE","§7Summon a Shadow Soldier","§7Stored shadows: §5"+d.shadows,"§eClick to summon"));
        inv.setItem(26,item(Material.BARRIER,"§cClose"));
        p.openInventory(inv);
    }

    private ItemStack stat(Material m,String name,int value,String effect) { return item(m,name,"§7Current: §f"+value,"§7Effect: §f"+effect,"§eClick to spend 1 stat point"); }
    private ItemStack item(Material m,String name,String... lore) {
        ItemStack s=new ItemStack(m); ItemMeta meta=s.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&',name)); meta.setLore(Arrays.asList(lore)); s.setItemMeta(meta); return s;
    }

    @EventHandler public void menuClick(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof MenuHolder)) return;
        e.setCancelled(true); if(!(e.getWhoClicked() instanceof Player p)) return;
        int slot=e.getRawSlot(); if(slot<0||slot>=e.getView().getTopInventory().getSize()) return;
        Data d=get(p);
        switch(slot) {
            case 10 -> upgrade(p,d,"str"); case 11 -> upgrade(p,d,"agi"); case 12 -> upgrade(p,d,"vit");
            case 13 -> upgrade(p,d,"intel"); case 14 -> upgrade(p,d,"sense");
            case 19 -> skill(p,"step"); case 21 -> skill(p,"presence"); case 23 -> summon(p,d);
            case 26 -> { p.closeInventory(); return; } default -> { return; }
        }
        saveData(); openMenu(p);
    }

    private void upgrade(Player p,Data d,String stat) {
        if(d.points<=0) { p.sendMessage(msg("SYSTEM"," No stat points available.",NamedTextColor.RED)); return; }
        int value=switch(stat){case "str"->d.str;case "agi"->d.agi;case "vit"->d.vit;case "intel"->d.intel;default->d.sense;};
        if(value>=getConfig().getInt("stats.max-stat",100)) { p.sendMessage(msg("SYSTEM"," Stat limit reached.",NamedTextColor.RED)); return; }
        switch(stat){case "str"->d.str++;case "agi"->d.agi++;case "vit"->d.vit++;case "intel"->d.intel++;default->d.sense++;}
        d.points--; applyStats(p); p.sendMessage(msg("SYSTEM"," "+stat.toUpperCase(Locale.ROOT)+" increased.",NamedTextColor.GREEN));
    }

    private void skill(Player p,String skill) {
        int seconds=getConfig().getInt(skill.equals("step")?"skills.shadow-step-cooldown-seconds":"skills.monarch-presence-cooldown-seconds",skill.equals("step")?30:45);
        long now=System.currentTimeMillis(); Map<String,Long> map=cooldowns.computeIfAbsent(p.getUniqueId(),k->new HashMap<>());
        long ready=map.getOrDefault(skill,0L);
        if(now<ready) { p.sendMessage(msg("SYSTEM"," Cooldown: "+((ready-now+999)/1000)+"s",NamedTextColor.RED)); return; }
        map.put(skill,now+seconds*1000L);
        if(skill.equals("step")) { p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,120,1)); p.sendMessage(msg("SKILL"," SHADOW STEP activated.",NamedTextColor.AQUA)); p.playSound(p.getLocation(),Sound.ENTITY_ENDERMAN_TELEPORT,1,1.4f); }
        else { p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,200,1)); p.sendMessage(msg("SKILL"," MONARCH'S PRESENCE activated.",NamedTextColor.DARK_PURPLE)); }
    }

    private void summon(Player p,Data d) {
        Set<UUID> list=active.computeIfAbsent(p.getUniqueId(),k->new HashSet<>());
        list.removeIf(id->{Entity en=Bukkit.getEntity(id);return en==null||!en.isValid();});
        if(d.shadows<=0) { p.sendMessage(msg("ARISE"," No extracted shadows available.",NamedTextColor.RED)); return; }
        if(list.size()>=getConfig().getInt("shadows.max-active",3)) { p.sendMessage(msg("ARISE"," Active shadow limit reached.",NamedTextColor.RED)); return; }
        Wolf wolf=p.getWorld().spawn(p.getLocation().add(1,0,0),Wolf.class);
        wolf.setAdult(); wolf.setTamed(true); wolf.setOwner(p); wolf.setCollarColor(DyeColor.BLACK);
        wolf.setCustomName("§8Shadow Soldier"); wolf.setCustomNameVisible(true); wolf.setPersistent(true);
        wolf.getPersistentDataContainer().set(shadowKey,PersistentDataType.STRING,p.getUniqueId().toString());
        list.add(wolf.getUniqueId());
        Monster target=p.getNearbyEntities(12,6,12).stream().filter(x->x instanceof Monster).map(x->(Monster)x)
                .min(Comparator.comparingDouble(x->x.getLocation().distanceSquared(p.getLocation()))).orElse(null);
        if(target!=null) wolf.setTarget(target);
        new BukkitRunnable(){public void run(){if(wolf.isValid())wolf.remove();list.remove(wolf.getUniqueId());}}
                .runTaskLater(this,getConfig().getInt("shadows.lifetime-seconds",180)*20L);
        p.sendMessage(msg("ARISE"," Your Shadow Soldier has risen.",NamedTextColor.DARK_PURPLE));
        p.playSound(p.getLocation(),Sound.ENTITY_WITHER_AMBIENT,.7f,1.3f);
    }

    private void removeAllShadows() {
        active.values().forEach(ids->ids.forEach(id->{Entity e=Bukkit.getEntity(id);if(e!=null)e.remove();}));
        active.clear();
    }
    private Component msg(String prefix,String text,NamedTextColor color) {
        return Component.text("["+prefix+"]",NamedTextColor.DARK_PURPLE).append(Component.text(text,color));
    }
    private static final class MenuHolder implements InventoryHolder {
        Inventory inv; @Override public Inventory getInventory(){return inv;}
    }
    private static final class Data {
        int level=1,xp=0,points=0,str=0,agi=0,vit=0,intel=0,sense=0,shadows=0;
    }
}
