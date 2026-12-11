package com.biomertp;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class BiomeRTP extends JavaPlugin implements TabExecutor, Listener {
    private static final String DEFAULT_GUI_TITLE = "&8✦ &6Biome RTP &8✦";
    private static final List<String> DESTINATIONS = List.of(
            "mushroom", "plains", "desert", "end", "badlands"
    );

    private final Random random = new Random();
    private final Map<String, Biome> biomes = new LinkedHashMap<>();
    private final Map<String, Deque<QueueEntry>> queues = new LinkedHashMap<>();
    private final Map<UUID, QueueEntry> playerQueues = new HashMap<>();
    private BukkitTask queueTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        registerDestinations();

        if (getCommand("rtp") == null || getCommand("rtpqueue") == null) {
            getLogger().severe("Commands are missing from plugin.yml. Disabling BiomeRTP.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getCommand("rtp").setExecutor(this);
        getCommand("rtp").setTabCompleter(this);
        getCommand("rtpqueue").setExecutor(this);
        getCommand("rtpqueue").setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);

        startQueueWorker();
        getLogger().info("BiomeRTP 1.1.1 enabled with five independent destination queues.");
    }

    private void registerDestinations() {
        biomes.put("mushroom", Biome.MUSHROOM_FIELDS);
        biomes.put("plains", Biome.PLAINS);
        biomes.put("desert", Biome.DESERT);
        biomes.put("end", Biome.THE_END);
        biomes.put("badlands", Biome.BADLANDS);

        for (String destination : DESTINATIONS) {
            queues.put(destination, new ArrayDeque<>());
        }
    }

    @Override
    public void onDisable() {
        if (queueTask != null) {
            queueTask.cancel();
            queueTask = null;
        }
        queues.values().forEach(Deque::clear);
        playerQueues.clear();
    }

    private void startQueueWorker() {
        long interval = Math.max(1L, getConfig().getLong("queue.ticks-between-attempts", 1L));
        queueTask = Bukkit.getScheduler().runTaskTimer(this, this::processQueues, 1L, interval);
    }

    private void processQueues() {
        for (String type : DESTINATIONS) {
            Deque<QueueEntry> queue = queues.get(type);
            if (queue == null || queue.isEmpty()) {
                continue;
            }

            QueueEntry entry = queue.peekFirst();
            if (entry == null) {
                continue;
            }

            Player player = Bukkit.getPlayer(entry.playerId);
            if (player == null || !player.isOnline()) {
                removeEntry(entry);
                continue;
            }

            World world = getDestinationWorld(type);
            if (world == null) {
                player.sendMessage(message("no-world", type));
                removeEntry(entry);
                continue;
            }

            entry.attempts++;
            Location target = findCandidate(world, type);
            if (target != null) {
                removeEntry(entry);
                player.teleportAsync(target).whenComplete((success, error) ->
                        Bukkit.getScheduler().runTask(this, () -> {
                            if (!player.isOnline()) {
                                return;
                            }
                            if (error == null && Boolean.TRUE.equals(success)) {
                                player.sendMessage(message("teleported", type));
                            } else {
                                player.sendMessage(message("failed", type));
                                if (error != null) {
                                    getLogger().warning("Teleport failed for " + player.getName() + ": " + error.getMessage());
                                }
                            }
                        }));
                continue;
            }

            int maxAttempts = Math.max(1, getConfig().getInt("max-attempts-per-player", 1000));
            if (entry.attempts >= maxAttempts) {
                removeEntry(entry);
                player.sendMessage(message("failed", type));
            }
        }
    }

    private Location findCandidate(World world, String type) {
        int minRadius = Math.max(0, getConfig().getInt("min-radius", 500));
        int maxRadius = Math.max(minRadius, getConfig().getInt("max-radius", 5000));

        Location spawn = world.getSpawnLocation();
        long radiusRange = (long) maxRadius - minRadius + 1L;
        int radius = (int) (minRadius + random.nextLong(radiusRange));
        double angle = random.nextDouble() * Math.PI * 2.0;
        int x = spawn.getBlockX() + (int) Math.round(Math.cos(angle) * radius);
        int z = spawn.getBlockZ() + (int) Math.round(Math.sin(angle) * radius);

        WorldBorder border = world.getWorldBorder();
        Location borderCheck = new Location(world, x + 0.5, spawn.getY(), z + 0.5);
        if (!border.isInside(borderCheck)) {
            return null;
        }

        int surfaceY = world.getHighestBlockYAt(x, z);
        int feetY = surfaceY + 1;
        if (surfaceY <= world.getMinHeight() || feetY + 1 >= world.getMaxHeight()) {
            return null;
        }

        if (world.getBiome(x, surfaceY, z) != biomes.get(type)) {
            return null;
        }

        Block floor = world.getBlockAt(x, surfaceY, z);
        Block feet = world.getBlockAt(x, feetY, z);
        Block head = world.getBlockAt(x, feetY + 1, z);
        if (!isSafeFloor(floor.getType()) || !feet.isPassable() || !head.isPassable()) {
            return null;
        }
        if (feet.isLiquid() || head.isLiquid()) {
            return null;
        }

        Location result = new Location(world, x + 0.5, feetY, z + 0.5);
        result.setYaw(random.nextFloat() * 360.0F);
        result.setPitch(0.0F);
        return result;
    }

    private boolean isSafeFloor(Material material) {
        if (material.isAir() || material.isLiquid()) {
            return false;
        }
        return switch (material) {
            case MAGMA_BLOCK, CAMPFIRE, SOUL_CAMPFIRE, CACTUS, SWEET_BERRY_BUSH,
                    POWDER_SNOW, FIRE, SOUL_FIRE, LAVA, POINTED_DRIPSTONE,
                    WITHER_ROSE, BIG_DRIPLEAF, SMALL_DRIPLEAF -> false;
            default -> true;
        };
    }

    private World getDestinationWorld(String type) {
        String worldName = getConfig().getString("worlds." + type, "");
        if (worldName == null || worldName.isBlank()) {
            return null;
        }
        return Bukkit.getWorld(worldName);
    }

    private void addToQueue(Player player, String type) {
        if (!biomes.containsKey(type)) {
            player.sendMessage(message("usage", ""));
            return;
        }

        QueueEntry existing = playerQueues.get(player.getUniqueId());
        if (existing != null) {
            player.sendMessage(message("queue-position", existing.type)
                    .replace("%position%", String.valueOf(positionOf(existing))));
            return;
        }

        if (getDestinationWorld(type) == null) {
            player.sendMessage(message("no-world", type));
            return;
        }

        QueueEntry entry = new QueueEntry(player.getUniqueId(), type);
        Deque<QueueEntry> queue = queues.get(type);
        queue.addLast(entry);
        playerQueues.put(player.getUniqueId(), entry);

        player.sendMessage(message("searching", type));
        player.sendMessage(message("queued", type)
                .replace("%position%", String.valueOf(queue.size())));
    }

    private int positionOf(QueueEntry target) {
        Deque<QueueEntry> queue = queues.get(target.type);
        if (queue == null) {
            return -1;
        }
        int position = 1;
        for (QueueEntry entry : queue) {
            if (entry == target) {
                return position;
            }
            position++;
        }
        return -1;
    }

    private void removeEntry(QueueEntry entry) {
        Deque<QueueEntry> queue = queues.get(entry.type);
        if (queue != null) {
            queue.remove(entry);
        }
        playerQueues.remove(entry.playerId, entry);
    }

    private void openMenu(Player player) {
        String title = color(getConfig().getString("gui.title", DEFAULT_GUI_TITLE));
        RtpMenuHolder holder = new RtpMenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inventory);

        addMenuItem(inventory, holder, 10, Material.RED_MUSHROOM, "mushroom", "&dMushroom Fields", "&7Dedicated mushroom world");
        addMenuItem(inventory, holder, 11, Material.GRASS_BLOCK, "plains", "&aPlains", "&7Dedicated plains world");
        addMenuItem(inventory, holder, 12, Material.SAND, "desert", "&eDesert", "&7Dedicated desert world");
        addMenuItem(inventory, holder, 14, Material.END_STONE, "end", "&5The End", "&7Dedicated End world");
        addMenuItem(inventory, holder, 15, Material.TERRACOTTA, "badlands", "&6Badlands", "&7Dedicated badlands world");

        player.openInventory(inventory);
    }

    private void addMenuItem(Inventory inventory, RtpMenuHolder holder, int slot,
                             Material material, String type, String displayName, String lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(displayName));
            meta.setLore(List.of(color(lore), color("&8Click to join this RTP queue")));
            item.setItemMeta(meta);
        }
        inventory.setItem(slot, item);
        holder.setDestination(slot, type);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!(event.getView().getTopInventory().getHolder() instanceof RtpMenuHolder holder)) {
            return;
        }

        event.setCancelled(true);
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= event.getView().getTopInventory().getSize()) {
            return;
        }

        String type = holder.getDestination(rawSlot);
        if (type == null) {
            return;
        }

        player.closeInventory();
        addToQueue(player, type);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        QueueEntry entry = playerQueues.get(event.getPlayer().getUniqueId());
        if (entry != null) {
            removeEntry(entry);
        }
    }

    private String message(String key, String type) {
        String prefix = getConfig().getString("messages.prefix", "&8[&6BiomeRTP&8] ");
        String body = getConfig().getString("messages." + key, "");
        return color(prefix + body.replace("%type%", type == null ? "" : type));
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String commandName = command.getName().toLowerCase(Locale.ROOT);

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("biomertp.admin")) {
                sender.sendMessage(ChatColor.RED + "You do not have permission to do that.");
                return true;
            }
            reloadConfig();
            sender.sendMessage(message("reload", ""));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used by a player.");
            return true;
        }

        if (commandName.equals("rtp")) {
            if (args.length == 0) {
                openMenu(player);
            } else if (args.length == 1) {
                addToQueue(player, args[0].toLowerCase(Locale.ROOT));
            } else {
                player.sendMessage(message("usage", ""));
            }
            return true;
        }

        if (args.length == 0) {
            player.sendMessage(ChatColor.YELLOW + "Usage: /rtpqueue <destination|leave|status>");
            return true;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (subcommand.equals("leave")) {
            QueueEntry entry = playerQueues.get(player.getUniqueId());
            if (entry == null) {
                player.sendMessage(message("not-queued", ""));
            } else {
                removeEntry(entry);
                player.sendMessage(message("left", ""));
            }
            return true;
        }

        if (subcommand.equals("status")) {
            QueueEntry entry = playerQueues.get(player.getUniqueId());
            if (entry == null) {
                player.sendMessage(message("not-queued", ""));
            } else {
                player.sendMessage(message("queue-position", entry.type)
                        .replace("%position%", String.valueOf(positionOf(entry))));
            }
            return true;
        }

        addToQueue(player, subcommand);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }

        List<String> options = new ArrayList<>(DESTINATIONS);
        if (command.getName().equalsIgnoreCase("rtpqueue")) {
            options.add("leave");
            options.add("status");
        }
        if (sender.hasPermission("biomertp.admin")) {
            options.add("reload");
        }

        String prefix = args[0].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.startsWith(prefix));
        return options;
    }

    private static final class QueueEntry {
        private final UUID playerId;
        private final String type;
        private int attempts;

        private QueueEntry(UUID playerId, String type) {
            this.playerId = playerId;
            this.type = type;
        }
    }

    private static final class RtpMenuHolder implements InventoryHolder {
        private final Map<Integer, String> destinations = new HashMap<>();
        private Inventory inventory;

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        private void setDestination(int slot, String type) {
            destinations.put(slot, type);
        }

        private String getDestination(int slot) {
            return destinations.get(slot);
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
