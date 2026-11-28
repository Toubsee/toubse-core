package de.toubse.toubsecore;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ToubseCore extends JavaPlugin implements Listener, CommandExecutor {

    private final Map<UUID, String> staffRanks = new ConcurrentHashMap<>();

    private record Rank(String id, String name, long price, Material material, NamedTextColor color, String description) {}

    private final List<Rank> ranks = List.of(
            new Rank("iron", "Iron", 10000, Material.IRON_INGOT, NamedTextColor.GRAY, "Der Anfang deiner Reise."),
            new Rank("bronze", "Bronze", 25000, Material.COPPER_INGOT, NamedTextColor.GOLD, "Dein erster Aufstieg."),
            new Rank("silver", "Silver", 50000, Material.IRON_BLOCK, NamedTextColor.WHITE, "Du machst Fortschritte."),
            new Rank("gold", "Gold", 100000, Material.GOLD_INGOT, NamedTextColor.GOLD, "Ein angesehener Spieler."),
            new Rank("platinum", "Platinum", 200000, Material.DIAMOND, NamedTextColor.AQUA, "Du gehoerst zur Elite."),
            new Rank("emerald", "Emerald", 350000, Material.EMERALD, NamedTextColor.GREEN, "Ein seltener Rang."),
            new Rank("diamond", "Diamond", 600000, Material.DIAMOND_BLOCK, NamedTextColor.AQUA, "Ein beeindruckender Aufstieg."),
            new Rank("master", "Master", 1000000, Material.NETHER_STAR, NamedTextColor.LIGHT_PURPLE, "Du bist ein Meister."),
            new Rank("grandmaster", "Grandmaster", 2000000, Material.NETHERITE_INGOT, NamedTextColor.DARK_PURPLE, "Nur wenige erreichen das."),
            new Rank("challenger", "Challenger", 5000000, Material.DRAGON_EGG, NamedTextColor.RED, "Der hoechste kaufbare Rang.")
    );

    private static class ShopHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }
    private static class MainHolder implements InventoryHolder { private Inventory inventory; public Inventory getInventory() { return inventory; } }
    private static class PerksHolder implements InventoryHolder { private Inventory inventory; public Inventory getInventory() { return inventory; } }
    private static class ShopMenuHolder implements InventoryHolder { private Inventory inventory; public Inventory getInventory() { return inventory; } }
    private static class ConfirmHolder implements InventoryHolder {
        private Inventory inventory;
        private final String rankId;
        private ConfirmHolder(String rankId) { this.rankId = rankId; }
        @Override public Inventory getInventory() { return inventory; }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        for (String name : new String[]{"menu","rang","ranks","spawn","setspawn","taler","pay","setrank","team","claim","home","sethome","delhome","tpa","tpaccept","tpdeny","warp","setwarp","delwarp","balance","feed","heal","fly","workbench","enderchest","kit","daily","shop","perks","homes"}) {
            if (getCommand(name) != null) getCommand(name).setExecutor(this);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) { createPlayerData(p); updateTab(p); updateScoreboard(p); }
        Bukkit.getScheduler().runTaskTimer(this, () -> { for (Player p : Bukkit.getOnlinePlayers()) updateScoreboard(p); }, 40L, 40L);
        // Jede Stunde +250 Taler Playtime-Belohnung
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                setTaler(p, getTaler(p) + 250);
                p.sendMessage(Component.text("+250 Taler fuer 1h Playtime.", NamedTextColor.GRAY));
            }
        }, 72000L, 72000L);
        getLogger().info("ToubseCore BLACKOUT wurde gestartet!");
    }
    @Override public void onDisable() { saveConfig(); }

    private String path(Player p) { return "players." + p.getUniqueId(); }
    private void createPlayerData(Player p) {
        String base = path(p);
        if (!getConfig().contains(base + ".taler")) getConfig().set(base + ".taler", 100L);
        if (!getConfig().contains(base + ".rank")) getConfig().set(base + ".rank", "unranked");
        String old = getConfig().getString(base + ".rank", "unranked");
        if (old.equalsIgnoreCase("VIP") || old.equalsIgnoreCase("MVP") || old.equalsIgnoreCase("Admin")) {
            getConfig().set(base + ".staffRank", old); getConfig().set(base + ".rank", "unranked");
        }
        if (!getConfig().contains(base + ".staffRank")) getConfig().set(base + ".staffRank", "Spieler");
        getConfig().set(base + ".name", p.getName());
        staffRanks.put(p.getUniqueId(), getConfig().getString(base + ".staffRank", "Spieler"));
        saveConfig();
    }
    private long getTaler(Player p) { return getConfig().getLong(path(p) + ".taler", 100L); }
    private void setTaler(Player p, long v) { getConfig().set(path(p) + ".taler", v); saveConfig(); }
    private String getPurchasedRank(Player p) { return getConfig().getString(path(p) + ".rank", "unranked"); }
    private int getRankIndex(String id) { for (int i=0;i<ranks.size();i++) if (ranks.get(i).id().equalsIgnoreCase(id)) return i; return -1; }
    private int getNextRankIndex(Player p) { return getRankIndex(getPurchasedRank(p)) + 1; }
    private String getDisplayRank(Player p) {
        String staff = staffRanks.getOrDefault(p.getUniqueId(), "Spieler");
        if (!staff.equalsIgnoreCase("Spieler")) return staff.toUpperCase();
        int i = getRankIndex(getPurchasedRank(p));
        return i >= 0 ? ranks.get(i).name() : "Spieler";
    }
    private NamedTextColor getRankColor(Player p) {
        String staff = staffRanks.getOrDefault(p.getUniqueId(), "Spieler");
        if (staff.equalsIgnoreCase("Admin")) return NamedTextColor.RED;
        if (staff.equalsIgnoreCase("MVP")) return NamedTextColor.GOLD;
        if (staff.equalsIgnoreCase("VIP")) return NamedTextColor.GREEN;
        int i = getRankIndex(getPurchasedRank(p));
        return i >= 0 ? ranks.get(i).color() : NamedTextColor.GRAY;
    }
    private Component getPrefix(Player p) { return Component.text("[" + getDisplayRank(p) + "] ", getRankColor(p)); }
    private void updateTab(Player p) { p.playerListName(getPrefix(p).append(Component.text(p.getName(), NamedTextColor.WHITE))); }
    private void updateScoreboard(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sb.registerNewObjective("toubse", Criteria.DUMMY, Component.text("TOUBSE SMP", NamedTextColor.WHITE, TextDecoration.BOLD));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        // Scoreboard braucht unique Zeilen - deshalb mit Leerzeichen-Trick
        o.getScore("§8 ").setScore(5);
        o.getScore("§7Rang: §f" + getDisplayRank(p)).setScore(4);
        // Naechster Rang
        int next = getNextRankIndex(p);
        if (next < ranks.size()) o.getScore("§7Naechster: §f" + ranks.get(next).name() + " §8(" + ranks.get(next).price() + ")").setScore(3);
        else o.getScore("§7Naechster: §aMAX").setScore(3);
        o.getScore("§7Taler: §f" + getTaler(p)).setScore(2);
        o.getScore("§8Toubse SMP").setScore(1);
        p.setScoreboard(sb);
    }

    private ItemStack item(Material m, String name, List<String> lore) {
        ItemStack s = new ItemStack(m); ItemMeta meta = s.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.WHITE, TextDecoration.BOLD));
        meta.lore(lore.stream().<Component>map(l -> Component.text(l.replaceAll("§[0-9A-FK-ORa-fk-or]", ""), NamedTextColor.GRAY)).toList());
        s.setItemMeta(meta); return s;
    }
    private ItemStack rankItem(Rank r, String title, List<String> lore) {
        ItemStack s = item(r.material(), title, lore); ItemMeta meta = s.getItemMeta();
        try { meta.setItemModel(new NamespacedKey(this, "rank_" + r.id())); } catch (Exception ignored) {}
        s.setItemMeta(meta); return s;
    }
    private ItemStack pane(String n) { return item(Material.BLACK_STAINED_GLASS_PANE, n, List.of()); }

    // PERKS + MENUES v3
    private int perkHomes(Player p){ String r=getPurchasedRank(p); if(r.equals("bronze")) return 4; if(r.equals("silver")) return 5; if(r.equals("gold")) return 6; if(r.equals("platinum")) return 7; if(r.equals("emerald")) return 8; if(r.equals("diamond")) return 9; if(r.equals("master")) return 10; if(r.equals("grandmaster")) return 12; if(r.equals("challenger")) return 15; return 3; }
    private boolean hasPerk(Player p, String perk){ if(p.hasPermission("smp.admin")) return true; String s=staffRanks.getOrDefault(p.getUniqueId(),"Spieler"); if(s.equalsIgnoreCase("Admin")) return true; if(s.equalsIgnoreCase("MVP")) return !perk.equals("fly"); if(s.equalsIgnoreCase("VIP")) return perk.equals("workbench")||perk.equals("enderchest")||perk.equals("feed"); int i=getRankIndex(getPurchasedRank(p)); if(perk.equals("workbench")) return i>=1; if(perk.equals("enderchest")) return i>=2; if(perk.equals("feed")) return i>=3; if(perk.equals("kit")) return i>=4; if(perk.equals("heal")) return i>=5; if(perk.equals("fly")) return i>=7; return false; }
    private String perkNeed(String perk){ if(perk.equals("workbench")) return "Bronze"; if(perk.equals("enderchest")) return "Silver"; if(perk.equals("feed")) return "Gold"; if(perk.equals("kit")) return "Platinum"; if(perk.equals("heal")) return "Emerald"; if(perk.equals("fly")) return "Master"; return "Iron"; }
    private void openPerksMenu(Player p){
        PerksHolder h=new PerksHolder(); Inventory inv=Bukkit.createInventory(h, 36, Component.text("DEINE PERKS", NamedTextColor.WHITE, TextDecoration.BOLD)); h.inventory=inv;
        for(int i=0;i<36;i++) if(i<9||i>=27||i%9==0||i%9==8) inv.setItem(i, pane(" "));
        inv.setItem(4, item(Material.NETHER_STAR, "DEIN RANG: "+getDisplayRank(p), List.of("Homes: "+perkHomes(p), "Taler: "+getTaler(p))));
        String[][] perks={{"workbench","Workbench","CRAFTING_TABLE","Ueberall craften"},{"enderchest","Enderchest","ENDER_CHEST","Deine Enderchest ueberall"},{"feed","Feed","COOKED_BEEF","Hunger auffuellen"},{"kit","Kit","DIAMOND_SWORD","Taegliches Kit"},{"heal","Heal","GOLDEN_APPLE","Leben auffuellen"},{"fly","Fly","ELYTRA","Fliegen an/aus"}};
        int[] slots={10,11,12,13,14,15};
        for(int i=0;i<perks.length;i++){ boolean has=hasPerk(p, perks[i][0]); inv.setItem(slots[i], item(has?Material.valueOf(perks[i][2]):Material.GRAY_STAINED_GLASS_PANE, (has?"OK ":"X ")+perks[i][1], List.of(perks[i][3],"", has?"FREIGESCHALTET":"Brauchst: "+perkNeed(perks[i][0])))); }
        inv.setItem(31, item(Material.BARRIER, "ZURUECK", List.of("Zum Hauptmenue."))); p.openInventory(inv); }
    private void openMainMenu(Player p){
        MainHolder h=new MainHolder(); Inventory inv=Bukkit.createInventory(h, 54, Component.text("TOUBSE  /  MENUE", NamedTextColor.WHITE, TextDecoration.BOLD)); h.inventory=inv;
        for(int i=0;i<54;i++) if(i<9||i>=45||i%9==0||i%9==8) inv.setItem(i, pane(" "));
        inv.setItem(4, item(Material.NETHER_STAR, "TOUBSE SMP", List.of("BLACKOUT EDITION","","Rang: "+getDisplayRank(p),"Taler: "+getTaler(p))));
        inv.setItem(20, item(Material.DIAMOND, "RAENGE", List.of("Rang kaufen & aufsteigen","Aktuell: "+getDisplayRank(p),"Klicken zum Oeffnen.")));
        inv.setItem(21, item(Material.GRASS_BLOCK, "SPAWN", List.of("Zum Spawn teleportieren.")));
        inv.setItem(22, item(Material.GOLD_INGOT, "TALER", List.of("Du hast: "+getTaler(p)+" Taler","","/pay <Spieler> <Betrag>","/daily fuer Bonus")));
        inv.setItem(23, item(Material.DIAMOND_SWORD, "PERKS", List.of("Deine freigeschalteten Perks","Klicken zum Ansehen.")));
        inv.setItem(24, item(Material.CHEST, "SHOP", List.of("Items mit Taler kaufen","Klicken zum Oeffnen.")));
        inv.setItem(30, item(Material.PLAYER_HEAD, "TEAM", List.of("Team: "+(getConfig().getString(path(p)+".team")==null?"Keins":getConfig().getString(path(p)+".team")))));
        inv.setItem(31, item(Material.BEDROCK, "CLAIM", List.of("Chunk claimen","/claim im Chat")));
        inv.setItem(32, item(Material.ENDER_PEARL, "HOMES / TPA", List.of("Homes: "+perkHomes(p),"","/sethome <Name>","/home <Name>","/tpa <Spieler>")));
        inv.setItem(33, item(Material.COMPASS, "WARPS", List.of("/warp <Name>")));
        inv.setItem(49, item(Material.BARRIER, "SCHLIESSEN", List.of("Menue schliessen."))); p.openInventory(inv); p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.0f); }
    private void openShopMenu(Player p){
        ShopMenuHolder h=new ShopMenuHolder(); Inventory inv=Bukkit.createInventory(h, 45, Component.text("TOUBSE  /  SHOP", NamedTextColor.WHITE, TextDecoration.BOLD)); h.inventory=inv;
        for(int i=0;i<45;i++) if(i<9||i>=36||i%9==0||i%9==8) inv.setItem(i, pane(" "));
        inv.setItem(4, item(Material.GOLD_INGOT, "SHOP", List.of("Deine Taler: "+getTaler(p),"Klicke ein Item zum Kaufen.")));
        Material[] mats={Material.DIAMOND, Material.NETHERITE_INGOT, Material.ELYTRA, Material.TOTEM_OF_UNDYING, Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE, Material.BEACON, Material.DRAGON_EGG};
        String[] names={"Diamond","Netherite Ingot","Elytra","Totem","Golden Apple","Enchanted Apple","Beacon","Dragon Egg"};
        int[] prices={500,2000,5000,1500,200,1000,8000,20000}; int[] slots={19,20,21,22,23,24,25,29};
        for(int i=0;i<mats.length;i++) inv.setItem(slots[i], item(mats[i], names[i], List.of("Preis: "+prices[i]+" Taler","Klicken zum Kaufen.")));
        inv.setItem(40, item(Material.BARRIER, "ZURUECK", List.of("Zum Hauptmenue."))); p.openInventory(inv); }
    private void buyShopItem(Player p, int slot){ Material[] mats={Material.DIAMOND, Material.NETHERITE_INGOT, Material.ELYTRA, Material.TOTEM_OF_UNDYING, Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE, Material.BEACON, Material.DRAGON_EGG}; String[] names={"Diamond","Netherite Ingot","Elytra","Totem","Golden Apple","Enchanted Apple","Beacon","Dragon Egg"}; int[] prices={500,2000,5000,1500,200,1000,8000,20000}; int[] slots={19,20,21,22,23,24,25,29}; for(int i=0;i<slots.length;i++) if(slot==slots[i]){ if(getTaler(p)<prices[i]){ p.sendMessage(Component.text("Nicht genug Taler! Brauchst "+prices[i], NamedTextColor.GRAY)); return; } setTaler(p, getTaler(p)-prices[i]); p.getInventory().addItem(new ItemStack(mats[i])); p.sendMessage(Component.text(names[i]+" gekauft fuer "+prices[i]+" Taler!", NamedTextColor.WHITE)); updateScoreboard(p); openShopMenu(p); return; } }
    // ===== RANK MENU =====
    private void openRankShop(Player p) {
        ShopHolder h = new ShopHolder();
        Inventory inv = Bukkit.createInventory(h, 54, Component.text("TOUBSE  /  RANKED", NamedTextColor.WHITE, TextDecoration.BOLD));
        h.inventory = inv;
        for (int i=0;i<54;i++) if (i<9||i>=45||i%9==0||i%9==8) inv.setItem(i, pane(" "));
        inv.setItem(4, item(Material.NETHER_STAR, "TOUBSE RANKED", List.of("BLACKOUT EDITION","","Dein Rang: " + getDisplayRank(p),"Deine Taler: " + getTaler(p),"","Steige Rang fuer Rang auf.")));
        int[] slots = {10,11,12,13,14,15,16,20,22,24};
        int current = getRankIndex(getPurchasedRank(p)); int next = current + 1;
        for (int i=0;i<ranks.size();i++) {
            Rank r = ranks.get(i); boolean owned = i<=current; boolean avail = i==next;
            List<String> lore = new ArrayList<>(); lore.add(""); lore.add(r.description()); lore.add(""); lore.add("Preis: " + r.price() + " Taler"); lore.add("");
            if (owned) lore.add("BEREITS ERREICHT");
            else if (avail) { lore.add("DEIN NAECHSTER RANG"); lore.add("Zum Kaufen anklicken."); }
            else { lore.add("GESPERRT"); lore.add("Kaufe zuerst den vorherigen Rang."); }
            if (owned) inv.setItem(slots[i], item(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "✓ " + r.name(), lore));
            else if (avail) inv.setItem(slots[i], rankItem(r, r.name(), lore));
            else inv.setItem(slots[i], item(Material.GRAY_STAINED_GLASS_PANE, r.name(), lore));
        }
        inv.setItem(49, item(Material.BARRIER, "SCHLIESSEN", List.of("Shop schliessen.")));
        p.openInventory(inv); p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.0f);
    }
    private void openConfirmation(Player p, Rank r) {
        ConfirmHolder h = new ConfirmHolder(r.id());
        Inventory inv = Bukkit.createInventory(h, 27, Component.text("KAUF BESTAETIGEN", NamedTextColor.WHITE, TextDecoration.BOLD));
        h.inventory = inv;
        for (int i=0;i<27;i++) if (i<9||i>=18||i%9==0||i%9==8) inv.setItem(i, pane(" "));
        inv.setItem(11, item(Material.LIME_STAINED_GLASS_PANE, "KAUFEN", List.of("Rang: " + r.name(), "Preis: " + r.price() + " Taler", "Klicke zum Kaufen.")));
        inv.setItem(13, rankItem(r, r.name(), List.of(r.description(), "Preis: " + r.price() + " Taler")));
        inv.setItem(15, item(Material.BARRIER, "ABBRECHEN", List.of("Zurueck zum Rang-Shop.")));
        p.openInventory(inv);
    }
    private void buyRank(Player p, String rankId) {
        int idx = getRankIndex(rankId);
        if (idx < 0 || idx != getNextRankIndex(p)) { p.sendMessage(Component.text("Dieser Rang ist nicht verfuegbar.", NamedTextColor.WHITE)); openRankShop(p); return; }
        Rank r = ranks.get(idx);
        if (getTaler(p) < r.price()) { p.sendMessage(Component.text("Du hast nicht genug Taler. Dir fehlen " + (r.price()-getTaler(p)) + " Taler.", NamedTextColor.GRAY)); p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); openRankShop(p); return; }
        setTaler(p, getTaler(p) - r.price());
        getConfig().set(path(p) + ".rank", r.id()); saveConfig(); updateTab(p); updateScoreboard(p);
        p.sendMessage(Component.text("Rang freigeschaltet: " + r.name(), NamedTextColor.WHITE));
        Bukkit.broadcast(Component.text("» ", NamedTextColor.GRAY).append(getPrefix(p)).append(Component.text(p.getName() + " hat den Rang " + r.name() + " erreicht!", NamedTextColor.WHITE)));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.1f);
        openRankShop(p);
    }

    @EventHandler public void onInventoryClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory(); InventoryHolder h = top.getHolder();
        if (!(h instanceof ShopHolder) && !(h instanceof ConfirmHolder) && !(h instanceof MainHolder) && !(h instanceof PerksHolder) && !(h instanceof ShopMenuHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getRawSlot() < 0 || e.getRawSlot() >= top.getSize()) return;
        int slot = e.getRawSlot();
        if (h instanceof ShopHolder) {
            if (slot == 49) { p.closeInventory(); return; }
            int[] slots = {10,11,12,13,14,15,16,20,22,24};
            for (int i=0;i<slots.length;i++) if (slot==slots[i] && i==getNextRankIndex(p)) { openConfirmation(p, ranks.get(i)); return; }
        } else if (h instanceof MainHolder) { if (slot==20) openRankShop(p); else if (slot==21) { p.closeInventory(); Location s=getConfig().getLocation("spawn"); if(s!=null) p.teleport(s); } else if (slot==23) openPerksMenu(p); else if (slot==24) openShopMenu(p); else if (slot==49) p.closeInventory(); return; } else if (h instanceof PerksHolder) { if (slot==31) openMainMenu(p); return; } else if (h instanceof ShopMenuHolder) { if (slot==40) openMainMenu(p); else buyShopItem(p, slot); return; } else if (h instanceof ConfirmHolder c) {
            if (slot == 11) buyRank(p, c.rankId);
            else if (slot == 15) openRankShop(p);
        }
    }
    @EventHandler public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer(); Component prefix = getPrefix(p);
        e.renderer((src, name, msg, viewer) -> prefix.append(Component.text(src.getName(), NamedTextColor.WHITE)).append(Component.text(" » ", NamedTextColor.DARK_GRAY)).append(msg));
    }
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer(); createPlayerData(p); updateTab(p); updateScoreboard(p);
        Location spawn = getConfig().getLocation("spawn"); if (spawn != null && spawn.getWorld() != null) p.teleport(spawn);
        e.joinMessage(Component.text("» ", NamedTextColor.GRAY).append(getPrefix(p)).append(Component.text(p.getName() + " ist beigetreten.", NamedTextColor.WHITE)));
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) { e.quitMessage(Component.text("» " + e.getPlayer().getName() + " hat den Server verlassen.", NamedTextColor.GRAY)); }
    @EventHandler public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity(); Player k = v.getKiller();
        if (k != null && k != v) { setTaler(k, getTaler(k)+50); k.sendMessage(Component.text("+50 Taler fuer den Kill.", NamedTextColor.GRAY)); updateScoreboard(k); }
    }

    // Helpers fuer andere Systeme
    private Location getLoc(String key) { return getConfig().getLocation(key); }
    private void setLoc(String key, Location l) { getConfig().set(key, l); saveConfig(); }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String c = cmd.getName().toLowerCase();
        switch (c) {
            case "menu" -> { if (sender instanceof Player p) openMainMenu(p); return true; } case "rang", "ranks" -> { if (sender instanceof Player p) openRankShop(p); return true; } case "perks" -> { if (sender instanceof Player p) openPerksMenu(p); return true; } case "shop" -> { if (sender instanceof Player p) openShopMenu(p); return true; } case "daily" -> { if (!(sender instanceof Player p)) return true; long last=getConfig().getLong("daily."+p.getUniqueId(),0); long now=System.currentTimeMillis(); if(now-last<86400000L){ p.sendMessage(Component.text("Daily schon abgeholt!", NamedTextColor.GRAY)); return true; } getConfig().set("daily."+p.getUniqueId(), now); saveConfig(); int rw=500+Math.max(0,getRankIndex(getPurchasedRank(p)))*100; setTaler(p, getTaler(p)+rw); updateScoreboard(p); p.sendMessage(Component.text("Daily: +"+rw+" Taler!", NamedTextColor.WHITE)); return true; } case "feed" -> { if (sender instanceof Player p) { if(!hasPerk(p,"feed")){p.sendMessage(Component.text("Brauchst Gold! /rang",NamedTextColor.GRAY)); return true;} p.setFoodLevel(20); p.setSaturation(20); p.sendMessage(Component.text("Gefuettert!",NamedTextColor.WHITE)); } return true; } case "heal" -> { if (sender instanceof Player p) { if(!hasPerk(p,"heal")){p.sendMessage(Component.text("Brauchst Emerald! /rang",NamedTextColor.GRAY)); return true;} p.setHealth(p.getMaxHealth()); p.sendMessage(Component.text("Geheilt!",NamedTextColor.WHITE)); } return true; } case "fly" -> { if (sender instanceof Player p) { if(!hasPerk(p,"fly")){p.sendMessage(Component.text("Brauchst Master! /rang",NamedTextColor.GRAY)); return true;} p.setAllowFlight(!p.getAllowFlight()); p.sendMessage(Component.text("Fly: "+(p.getAllowFlight()?"AN":"AUS"),NamedTextColor.WHITE)); } return true; } case "workbench" -> { if (sender instanceof Player p) { if(!hasPerk(p,"workbench")){p.sendMessage(Component.text("Brauchst Bronze! /rang",NamedTextColor.GRAY)); return true;} p.openWorkbench(null,true); } return true; } case "enderchest" -> { if (sender instanceof Player p) { if(!hasPerk(p,"enderchest")){p.sendMessage(Component.text("Brauchst Silver! /rang",NamedTextColor.GRAY)); return true;} p.openInventory(p.getEnderChest()); } return true; } case "kit" -> { if (sender instanceof Player p) { if(!hasPerk(p,"kit")){p.sendMessage(Component.text("Brauchst Platinum! /rang",NamedTextColor.GRAY)); return true;} p.getInventory().addItem(new ItemStack(Material.DIAMOND_SWORD), new ItemStack(Material.DIAMOND_PICKAXE), new ItemStack(Material.COOKED_BEEF,32)); p.sendMessage(Component.text("Kit erhalten!",NamedTextColor.WHITE)); } return true; } case "homes" -> { if (sender instanceof Player p) { var sec=getConfig().getConfigurationSection("homes."+p.getUniqueId()); p.sendMessage(Component.text("Homes: "+(sec==null?"Keine":String.join(", ", sec.getKeys(false))), NamedTextColor.WHITE)); } return true; }
            case "spawn" -> {
                if (!(sender instanceof Player p)) return true;
                Location s = getConfig().getLocation("spawn");
                if (s==null||s.getWorld()==null) { p.sendMessage(Component.text("Es wurde noch kein Spawn gesetzt.", NamedTextColor.WHITE)); return true; }
                p.teleport(s); p.sendMessage(Component.text("Du wurdest zum Spawn teleportiert.", NamedTextColor.WHITE)); return true;
            }
            case "setspawn" -> {
                if (!(sender instanceof Player p)) return true;
                if (!p.hasPermission("toubse.setspawn") && !p.hasPermission("smp.admin")) { p.sendMessage(Component.text("Keine Berechtigung.", NamedTextColor.WHITE)); return true; }
                getConfig().set("spawn", p.getLocation()); saveConfig(); p.sendMessage(Component.text("Spawn wurde gesetzt.", NamedTextColor.WHITE)); return true;
            }
            case "taler" -> { if (sender instanceof Player p) p.sendMessage(Component.text("Du besitzt " + getTaler(p) + " Taler.", NamedTextColor.WHITE)); return true; }
            case "pay" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length!=2) { p.sendMessage(Component.text("Benutzung: /pay <Spieler> <Betrag>", NamedTextColor.GRAY)); return true; }
                Player t = Bukkit.getPlayerExact(args[0]); if (t==null||t.equals(p)) { p.sendMessage(Component.text("Ungueltiger Empfaenger.", NamedTextColor.WHITE)); return true; }
                long amt; try { amt=Long.parseLong(args[1]); } catch (Exception ex) { p.sendMessage(Component.text("Ungueltiger Betrag.", NamedTextColor.WHITE)); return true; }
                if (amt<=0||getTaler(p)<amt) { p.sendMessage(Component.text("Betrag ungueltig oder Kontostand reicht nicht.", NamedTextColor.WHITE)); return true; }
                setTaler(p, getTaler(p)-amt); setTaler(t, getTaler(t)+amt); updateScoreboard(p); updateScoreboard(t);
                p.sendMessage(Component.text(amt + " Taler an " + t.getName() + " ueberwiesen.", NamedTextColor.WHITE));
                t.sendMessage(Component.text("Du hast " + amt + " Taler erhalten.", NamedTextColor.WHITE)); return true;
            }
            case "setrank" -> {
                if (!sender.hasPermission("toubse.setrank") && !sender.hasPermission("smp.admin")) { sender.sendMessage(Component.text("Keine Berechtigung.", NamedTextColor.WHITE)); return true; }
                if (args.length!=2) { sender.sendMessage(Component.text("Benutzung: /setrank <Spieler> <Spieler/VIP/MVP/Admin>", NamedTextColor.GRAY)); return true; }
                Player t = Bukkit.getPlayerExact(args[0]); if (t==null) { sender.sendMessage(Component.text("Spieler ist nicht online.", NamedTextColor.WHITE)); return true; }
                String r = args[1].toLowerCase(); if (!List.of("spieler","vip","mvp","admin").contains(r)) { sender.sendMessage(Component.text("Erlaubt: Spieler, VIP, MVP, Admin.", NamedTextColor.GRAY)); return true; }
                String f = switch(r){ case "vip"->"VIP"; case "mvp"->"MVP"; case "admin"->"Admin"; default->"Spieler"; };
                staffRanks.put(t.getUniqueId(), f); getConfig().set(path(t)+".staffRank", f); saveConfig(); updateTab(t); updateScoreboard(t);
                sender.sendMessage(Component.text("Staff-Rang von " + t.getName() + " auf " + f + " gesetzt.", NamedTextColor.WHITE)); return true;
            }
            // --- SMP Zusatz: Team / Claim / Home / TPA / Warp / Balance ---
            case "team" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length==0) { p.sendMessage(Component.text("/team create <Name> | /team join <Name> | /team leave | /team info", NamedTextColor.GRAY)); return true; }
                if (args[0].equalsIgnoreCase("create") && args.length==2) { getConfig().set("teams."+args[1]+".owner", p.getUniqueId().toString()); getConfig().set("teams."+args[1]+".members", List.of(p.getUniqueId().toString())); getConfig().set(path(p)+".team", args[1]); saveConfig(); p.sendMessage(Component.text("Team "+args[1]+" erstellt!", NamedTextColor.WHITE)); }
                else if (args[0].equalsIgnoreCase("join") && args.length==2) { if(!getConfig().contains("teams."+args[1])){p.sendMessage(Component.text("Team nicht gefunden!",NamedTextColor.WHITE)); return true;} List<String> m=new ArrayList<>(getConfig().getStringList("teams."+args[1]+".members")); m.add(p.getUniqueId().toString()); getConfig().set("teams."+args[1]+".members",m); getConfig().set(path(p)+".team",args[1]); saveConfig(); p.sendMessage(Component.text("Team beigetreten!",NamedTextColor.WHITE)); }
                else if (args[0].equalsIgnoreCase("leave")) { String t=getConfig().getString(path(p)+".team"); getConfig().set(path(p)+".team",null); saveConfig(); p.sendMessage(Component.text("Team "+t+" verlassen!",NamedTextColor.WHITE)); }
                else if (args[0].equalsIgnoreCase("info")) { String t=getConfig().getString(path(p)+".team"); p.sendMessage(Component.text("Team: "+(t==null?"Keins":t),NamedTextColor.WHITE)); }
                return true;
            }
            case "claim" -> {
                if (!(sender instanceof Player p)) return true;
                var chunk = p.getChunk(); String key = chunk.getWorld().getName()+";"+chunk.getX()+";"+chunk.getZ();
                if (args.length>0 && args[0].equalsIgnoreCase("unclaim")) { getConfig().set("claims."+key,null); saveConfig(); p.sendMessage(Component.text("Claim entfernt!",NamedTextColor.WHITE)); return true; }
                if (getConfig().contains("claims."+key)) { p.sendMessage(Component.text("Chunk schon geclaimed!",NamedTextColor.WHITE)); return true; }
                getConfig().set("claims."+key+".owner", p.getUniqueId().toString()); saveConfig(); p.sendMessage(Component.text("Chunk geclaimed!",NamedTextColor.WHITE)); return true;
            }
            case "sethome" -> { if (sender instanceof Player p && args.length==1) { setLoc("homes."+p.getUniqueId()+"."+args[0].toLowerCase(), p.getLocation()); p.sendMessage(Component.text("Home "+args[0]+" gesetzt!",NamedTextColor.WHITE)); } return true; }
            case "home" -> { if (sender instanceof Player p && args.length==1) { Location l=getLoc("homes."+p.getUniqueId()+"."+args[0].toLowerCase()); if(l==null){p.sendMessage(Component.text("Home nicht gefunden!",NamedTextColor.WHITE)); return true;} p.teleport(l); p.sendMessage(Component.text("Teleportiert zu "+args[0],NamedTextColor.WHITE)); } return true; }
            case "delhome" -> { if (sender instanceof Player p && args.length==1) { getConfig().set("homes."+p.getUniqueId()+"."+args[0].toLowerCase(),null); saveConfig(); p.sendMessage(Component.text("Home geloescht!",NamedTextColor.WHITE)); } return true; }
            case "tpa" -> { if (sender instanceof Player p && args.length==1) { Player t=Bukkit.getPlayerExact(args[0]); if(t==null){p.sendMessage(Component.text("Spieler nicht online!",NamedTextColor.WHITE)); return true;} getConfig().set("tpa."+t.getUniqueId(), p.getUniqueId().toString()); saveConfig(); p.sendMessage(Component.text("Anfrage an "+t.getName()+" gesendet!",NamedTextColor.WHITE)); t.sendMessage(Component.text(p.getName()+" will sich zu dir teleportieren! /tpaccept /tpdeny",NamedTextColor.WHITE)); } return true; }
            case "tpaccept" -> { if (sender instanceof Player p) { String from=getConfig().getString("tpa."+p.getUniqueId()); if(from==null){p.sendMessage(Component.text("Keine offene Anfrage!",NamedTextColor.WHITE)); return true;} Player f=Bukkit.getPlayer(UUID.fromString(from)); if(f!=null) f.teleport(p.getLocation()); getConfig().set("tpa."+p.getUniqueId(),null); saveConfig(); p.sendMessage(Component.text("Anfrage angenommen!",NamedTextColor.WHITE)); } return true; }
            case "tpdeny" -> { if (sender instanceof Player p) { getConfig().set("tpa."+p.getUniqueId(),null); saveConfig(); p.sendMessage(Component.text("Anfrage abgelehnt!",NamedTextColor.WHITE)); } return true; }
            case "warp" -> { if (sender instanceof Player p && args.length==1) { Location l=getLoc("warps."+args[0].toLowerCase()); if(l==null){p.sendMessage(Component.text("Warp nicht gefunden!",NamedTextColor.WHITE)); return true;} p.teleport(l); } else if (sender instanceof Player p) { p.sendMessage(Component.text("Warps: "+(getConfig().contains("warps")?String.join(", ", getConfig().getConfigurationSection("warps").getKeys(false)):"Keine"),NamedTextColor.WHITE)); } return true; }
            case "setwarp" -> { if (sender instanceof Player p && args.length==1 && (p.hasPermission("smp.admin")||p.hasPermission("toubse.setspawn"))) { setLoc("warps."+args[0].toLowerCase(), p.getLocation()); p.sendMessage(Component.text("Warp "+args[0]+" gesetzt!",NamedTextColor.WHITE)); } return true; }
            case "balance" -> { if (sender instanceof Player p) p.sendMessage(Component.text("Du besitzt " + getTaler(p) + " Taler.", NamedTextColor.WHITE)); return true; }
        }
        return false;
    }
}
