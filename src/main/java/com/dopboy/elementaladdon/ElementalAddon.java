package com.dopboy.elementaladdon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class ElementalAddon extends JavaPlugin implements Listener, TabCompleter {

    private static final int MAX_LEVEL = 5;

    private final Map<UUID, Element> elements = new HashMap<>();
    private final Map<UUID, Integer> levels = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Set<UUID> spinning = new HashSet<>();
    private final Random random = new Random();

    private File dataFile;
    private NamespacedKey stoneTypeKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        stoneTypeKey = NamespacedKey.fromString("elementalstones:stone_type");
        dataFile = new File(getDataFolder(), "data.yml");
        loadData();
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTask(this, this::installGates);
        for (String name : new String[]{"spin", "randomelement", "elementlevel", "elementreset"}) {
            if (getCommand(name) != null) {
                getCommand(name).setTabCompleter(this);
            }
        }
    }

    // ------------------------------------------------------------------ data

    private void loadData() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection sec = data.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                Element e = Element.parse(sec.getString(key + ".element", ""));
                if (e == null) continue;
                elements.put(id, e);
                levels.put(id, Math.max(1, Math.min(MAX_LEVEL, sec.getInt(key + ".level", 1))));
                kills.put(id, sec.getInt(key + ".kills", 0));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void saveData() {
        YamlConfiguration out = new YamlConfiguration();
        for (Map.Entry<UUID, Element> en : elements.entrySet()) {
            String base = "players." + en.getKey();
            out.set(base + ".element", en.getValue().name());
            out.set(base + ".level", levels.getOrDefault(en.getKey(), 1));
            out.set(base + ".kills", kills.getOrDefault(en.getKey(), 0));
        }
        try {
            out.save(dataFile);
        } catch (IOException ex) {
            getLogger().warning("Could not save data.yml: " + ex.getMessage());
        }
    }

    // --------------------------------------------------------------- helpers

    private void msg(CommandSender to, String text) {
        to.sendMessage(Component.text("[Elements] ", NamedTextColor.GOLD)
                .append(Component.text(text, NamedTextColor.GRAY)));
    }

    private boolean isStone(ItemStack item) {
        if (item == null || stoneTypeKey == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(stoneTypeKey, PersistentDataType.STRING);
    }

    private void removeStones(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isStone(contents[i])) inv.setItem(i, null);
        }
    }

    private void handOutStone(Player p, Element e) {
        removeStones(p);
        String cmd = getConfig().getString("give-command", "es give %player% %stone% 2")
                .replace("%player%", p.getName())
                .replace("%stone%", e.name());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    private void assignElement(Player p, Element e) {
        UUID id = p.getUniqueId();
        elements.put(id, e);
        levels.put(id, 1);
        kills.put(id, 0);
        saveData();
        handOutStone(p, e);
    }

    private Element randomElement() {
        Element[] all = Element.values();
        return all[random.nextInt(all.length)];
    }

    // ------------------------------------------------------------------ spin

    private void startSpin(Player target, Element forced) {
        UUID id = target.getUniqueId();
        if (!spinning.add(id)) return;
        Element result = forced != null ? forced : randomElement();
        int steps = Math.max(8, getConfig().getInt("spin-steps", 28));

        List<Element> seq = new ArrayList<>();
        Element prev = null;
        for (int i = 0; i < steps - 1; i++) {
            Element pick;
            do {
                pick = randomElement();
            } while (pick == prev || (i == steps - 2 && pick == result));
            seq.add(pick);
            prev = pick;
        }
        seq.add(result);
        spinStep(target, seq, 0);
    }

    private void spinStep(Player p, List<Element> seq, int i) {
        if (!p.isOnline()) {
            spinning.remove(p.getUniqueId());
            return;
        }
        Element e = seq.get(i);
        boolean last = i == seq.size() - 1;

        p.showTitle(Title.title(
                Component.text(e.display(), e.color, TextDecoration.BOLD),
                Component.text(last ? "Your element!" : "- - -", NamedTextColor.GRAY),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(last ? 3500 : 1500),
                        last ? Duration.ofMillis(600) : Duration.ZERO)));

        if (last) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            assignElement(p, e);
            spinning.remove(p.getUniqueId());
            return;
        }

        float pitch = Math.min(2f, 0.7f + i * 0.04f);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, pitch);

        double progress = (double) i / seq.size();
        long delay = 2 + Math.round(Math.pow(progress, 2.2) * 14);
        Bukkit.getScheduler().runTaskLater(this, () -> spinStep(p, seq, i + 1), delay);
    }

    // ---------------------------------------------------------------- levels

    private void addKill(Player killer) {
        UUID id = killer.getUniqueId();
        int level = levels.getOrDefault(id, 1);
        Element e = elements.get(id);
        if (e == null || level >= MAX_LEVEL) return;

        int needed = Math.max(1, getConfig().getInt("kills-per-level", 1));
        int count = kills.getOrDefault(id, 0) + 1;
        if (count < needed) {
            kills.put(id, count);
            saveData();
            killer.sendActionBar(Component.text("Kill " + count + "/" + needed + " for the next level",
                    NamedTextColor.GREEN));
            return;
        }
        level++;
        levels.put(id, level);
        kills.put(id, 0);
        saveData();

        killer.showTitle(Title.title(
                Component.text("Level " + level, e.color, TextDecoration.BOLD),
                Component.text("Unlocked: " + e.ability(level), NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(500))));
        killer.playSound(killer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();

        UUID vid = victim.getUniqueId();
        if (elements.containsKey(vid)) {
            levels.put(vid, 1);
            kills.put(vid, 0);
            saveData();
            msg(victim, "You died. Your element level is back to 1.");
        }
        if (killer != null && !killer.equals(victim)) {
            addKill(killer);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        if (!elements.containsKey(p.getUniqueId())) return;
        // Give ElementalStones a moment to return the stone, then make sure it is the Awakened one.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline()) handOutStone(p, elements.get(p.getUniqueId()));
        }, 40L);
    }

    // ----------------------------------------------------------- slot locking

    private boolean isLocked(Player p, int slot) {
        if (!elements.containsKey(p.getUniqueId())) return false;
        return levels.getOrDefault(p.getUniqueId(), 1) < slot;
    }

    /** True (and tells the player) if the player's level has not unlocked this slot (1-5). */
    private boolean locked(Player p, int slot) {
        if (!isLocked(p, slot)) return false;
        Element e = elements.get(p.getUniqueId());
        int level = levels.getOrDefault(p.getUniqueId(), 1);
        p.sendActionBar(Component.text(e.ability(slot) + " unlocks at Level " + slot
                + " (you are Level " + level + ")", NamedTextColor.RED));
        return true;
    }

    // ElementalStones ignores cancelled events, so cancelling is not enough. We wrap its ability
    // listeners so they are skipped entirely when the player's level has not unlocked the slot.

    private void installGates() {
        gate(PlayerInteractEvent.getHandlerList());
        gate(PlayerDropItemEvent.getHandlerList());
        gate(PlayerSwapHandItemsEvent.getHandlerList());
    }

    private void gate(HandlerList list) {
        int wrapped = 0;
        for (RegisteredListener rl : list.getRegisteredListeners()) {
            if (rl instanceof GatedListener) continue;
            if (!rl.getPlugin().getName().equals("ElementalStones")) continue;
            if (!rl.getListener().getClass().getSimpleName().equals("AbilityTriggerListener")) continue;
            list.unregister(rl);
            list.register(new GatedListener(rl, this));
            wrapped++;
        }
        getLogger().info("Level lock installed on " + wrapped + " ElementalStones listener(s).");
    }

    boolean shouldBlock(Event event) {
        if (event instanceof PlayerInteractEvent pi) {
            Action a = pi.getAction();
            if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return false;
            if (!isStone(pi.getItem())) return false;
            return isLocked(pi.getPlayer(), pi.getPlayer().isSneaking() ? 2 : 1);
        }
        if (event instanceof PlayerSwapHandItemsEvent sw) {
            Player p = sw.getPlayer();
            if (!isStone(p.getInventory().getItemInMainHand()) && !isStone(p.getInventory().getItemInOffHand())) {
                return false;
            }
            return isLocked(p, p.isSneaking() ? 4 : 3);
        }
        if (event instanceof PlayerDropItemEvent dr) {
            if (!isStone(dr.getItemDrop().getItemStack())) return false;
            return isLocked(dr.getPlayer(), 5);
        }
        return false;
    }

    private static class GatedListener extends RegisteredListener {
        private final RegisteredListener original;
        private final ElementalAddon addon;

        GatedListener(RegisteredListener original, ElementalAddon addon) {
            super(original.getListener(), (l, e) -> {
            }, original.getPriority(), original.getPlugin(), original.isIgnoringCancelled());
            this.original = original;
            this.addon = addon;
        }

        @Override
        public void callEvent(Event event) throws EventException {
            if (addon.shouldBlock(event)) return;
            original.callEvent(event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Action a = event.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        if (!isStone(event.getItem())) return;
        int slot = event.getPlayer().isSneaking() ? 2 : 1;
        if (locked(event.getPlayer(), slot)) {
            event.setCancelled(true);
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (!isStone(p.getInventory().getItemInMainHand()) && !isStone(p.getInventory().getItemInOffHand())) return;
        int slot = p.isSneaking() ? 4 : 3;
        if (locked(p, slot)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (!isStone(event.getItemDrop().getItemStack())) return;
        if (locked(event.getPlayer(), 5)) event.setCancelled(true);
    }

    // -------------------------------------------------------------- commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("elementaladdon.admin")) {
            msg(sender, "You don't have permission.");
            return true;
        }
        switch (command.getName().toLowerCase()) {
            case "spin": {
                Player target = null;
                Element forced = null;
                for (String a : args) {
                    Element el = Element.parse(a);
                    if (el != null) {
                        forced = el;
                    } else {
                        target = Bukkit.getPlayerExact(a);
                        if (target == null) {
                            msg(sender, "Player not found: " + a);
                            return true;
                        }
                    }
                }
                if (target == null) {
                    if (sender instanceof Player self) {
                        target = self;
                    } else {
                        msg(sender, "Usage: /spin <player> [element]");
                        return true;
                    }
                }
                startSpin(target, forced);
                return true;
            }
            case "randomelement": {
                if (args.length < 1) {
                    msg(sender, "Usage: /randomelement <player|all> [force]");
                    return true;
                }
                boolean force = args.length > 1 && args[1].equalsIgnoreCase("force");
                List<Player> targets = new ArrayList<>();
                if (args[0].equalsIgnoreCase("all")) {
                    targets.addAll(Bukkit.getOnlinePlayers());
                } else {
                    Player p = Bukkit.getPlayerExact(args[0]);
                    if (p == null) {
                        msg(sender, "Player not found: " + args[0]);
                        return true;
                    }
                    targets.add(p);
                }
                int given = 0, skipped = 0;
                for (Player p : targets) {
                    if (elements.containsKey(p.getUniqueId()) && !force) {
                        skipped++;
                        continue;
                    }
                    Element e = randomElement();
                    assignElement(p, e);
                    msg(p, "Your element is " + e.display() + "!");
                    given++;
                }
                msg(sender, "Gave random elements to " + given + " player(s)"
                        + (skipped > 0 ? ", skipped " + skipped + " who already have one (add 'force' to override)." : "."));
                return true;
            }
            case "elementlevel": {
                if (args.length < 1) {
                    msg(sender, "Usage: /elementlevel <player> [1-5]");
                    return true;
                }
                Player p = Bukkit.getPlayerExact(args[0]);
                if (p == null || !elements.containsKey(p.getUniqueId())) {
                    msg(sender, "That player is offline or has no element.");
                    return true;
                }
                UUID id = p.getUniqueId();
                if (args.length > 1) {
                    try {
                        int lvl = Integer.parseInt(args[1]);
                        levels.put(id, Math.max(1, Math.min(MAX_LEVEL, lvl)));
                        kills.put(id, 0);
                        saveData();
                    } catch (NumberFormatException ex) {
                        msg(sender, "Level must be a number from 1 to 5.");
                        return true;
                    }
                }
                msg(sender, p.getName() + ": " + elements.get(id).display() + ", Level " + levels.get(id));
                return true;
            }
            case "elementreset": {
                if (args.length < 1) {
                    msg(sender, "Usage: /elementreset <player>");
                    return true;
                }
                Player p = Bukkit.getPlayerExact(args[0]);
                if (p == null) {
                    msg(sender, "Player not found: " + args[0]);
                    return true;
                }
                UUID id = p.getUniqueId();
                elements.remove(id);
                levels.remove(id);
                kills.remove(id);
                saveData();
                removeStones(p);
                msg(sender, p.getName() + " no longer has an element.");
                return true;
            }
            default:
                return false;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase();
        String cmd = command.getName().toLowerCase();

        if (args.length == 1 || cmd.equals("spin")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            if (cmd.equals("randomelement")) out.add("all");
        }
        if (cmd.equals("spin")) {
            for (Element e : Element.values()) out.add(e.name());
        }
        if (cmd.equals("randomelement") && args.length == 2) out.add("force");
        if (cmd.equals("elementlevel") && args.length == 2) {
            for (int i = 1; i <= MAX_LEVEL; i++) out.add(String.valueOf(i));
        }
        out.removeIf(s -> !s.toLowerCase().startsWith(last));
        return out;
    }
}
