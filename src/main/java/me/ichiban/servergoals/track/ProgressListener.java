package me.ichiban.servergoals.track;

import io.papermc.paper.event.player.PlayerTradeEvent;
import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.goal.Goals;
import me.ichiban.servergoals.goal.ObjectiveType;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.inventory.ItemStack;

import java.util.EnumSet;
import java.util.Set;

// all MONITOR so cancelled stuff doesnt count
public final class ProgressListener implements Listener {

    // breaking these counts as a harvest if no player placed them
    private static final Set<Material> GROWN = EnumSet.of(Material.MELON, Material.PUMPKIN, Material.SUGAR_CANE,
            Material.CACTUS, Material.BAMBOO);

    private final ServerGoals plugin;
    private final PlacedBlocks placed;

    public ProgressListener(ServerGoals plugin, PlacedBlocks placed) {
        this.plugin = plugin;
        this.placed = placed;
    }

    private Goals goals() {
        return plugin.getGoals();
    }

    private void add(Player player, ObjectiveType type, Material what, long amount) {
        goals().progress(player, type, goal -> goal.targets().matches(what), amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Material type = block.getType();
        boolean wasPlaced = plugin.getSettings().ignorePlacedBlocks() && placed.isPlaced(block);

        Player player = event.getPlayer();
        if (wasPlaced) {
            placed.unmark(block);
            goals().takeBack(player, ObjectiveType.PLACE_BLOCKS, goal -> goal.targets().matches(type), 1);
        } else {
            add(player, ObjectiveType.BREAK_BLOCKS, type, 1);
        }
        if (goals().isTracking(ObjectiveType.HARVEST_CROPS) && isHarvest(block, wasPlaced)) {
            add(player, ObjectiveType.HARVEST_CROPS, type, 1);
        }
    }

    // planted crops are always marked as placed, so for them only the age matters
    private static boolean isHarvest(Block block, boolean wasPlaced) {
        if (block.getBlockData() instanceof Ageable crop && crop.getMaximumAge() > 0 && isCrop(block.getType())) {
            return crop.getAge() >= crop.getMaximumAge();
        }
        return !wasPlaced && GROWN.contains(block.getType());
    }

    private static boolean isCrop(Material type) {
        return switch (type) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART, COCOA, PITCHER_CROP -> true;
            default -> false;
        };
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Material type = event.getBlockPlaced().getType();
        add(event.getPlayer(), ObjectiveType.PLACE_BLOCKS, type, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        if (!goals().isTracking(ObjectiveType.KILL_MOBS)) return;
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();
        if (killer == null || entity instanceof Player) return;
        if (plugin.getSettings().ignoreSpawnerMobs() && entity.fromMobSpawner()) return;
        goals().progress(killer, ObjectiveType.KILL_MOBS, goal -> goal.targets().matches(entity), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (!goals().isTracking(ObjectiveType.BREED_ANIMALS) || !(event.getBreeder() instanceof Player player)) return;
        LivingEntity baby = event.getEntity();
        goals().progress(player, ObjectiveType.BREED_ANIMALS, goal -> goal.targets().matches(baby), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (!goals().isTracking(ObjectiveType.FISH) || event.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        if (!(event.getCaught() instanceof Item item)) return;
        ItemStack stack = item.getItemStack();
        add(event.getPlayer(), ObjectiveType.FISH, stack.getType(), stack.getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!goals().isTracking(ObjectiveType.CRAFT_ITEMS) || !(event.getWhoClicked() instanceof Player player)) return;
        if (event.getAction() == InventoryAction.NOTHING) return;
        ItemStack result = event.getRecipe().getResult();
        Material type = result.getType();

        if (event.isShiftClick()) {
            // shift click only crafts what fits in the inventory (nothing if its full)
            // so check 1 tick later what really came in, and never count more than the grid could make
            int times = Integer.MAX_VALUE;
            for (ItemStack ingredient : event.getInventory().getMatrix()) {
                if (ingredient != null && !ingredient.isEmpty()) times = Math.min(times, ingredient.getAmount());
            }
            long most = (long) result.getAmount() * (times == Integer.MAX_VALUE ? 1 : times);
            int before = count(player, type);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                long crafted = Math.min(most, count(player, type) - before);
                if (crafted > 0 && player.isOnline()) {
                    add(player, ObjectiveType.CRAFT_ITEMS, type, crafted);
                }
            });
            return;
        }
        // a normal click puts it on the cursor, so there has to be room
        ItemStack cursor = event.getView().getCursor();
        if (!cursor.isEmpty()
                && (!cursor.isSimilar(result) || cursor.getAmount() + result.getAmount() > cursor.getMaxStackSize())) {
            return;
        }
        // with a number key it goes in that hotbar slot, so it has to be empty
        if (event.getClick() == ClickType.NUMBER_KEY) {
            ItemStack slot = player.getInventory().getItem(event.getHotbarButton());
            if (slot != null && !slot.isEmpty()) return;
        }
        add(player, ObjectiveType.CRAFT_ITEMS, type, result.getAmount());
    }

    private static int count(Player player, Material type) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == type) total += item.getAmount();
        }
        return total;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSmelt(FurnaceExtractEvent event) {
        Material type = event.getItemType();
        add(event.getPlayer(), ObjectiveType.SMELT_ITEMS, type, event.getItemAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        Material type = event.getItem().getType();
        add(event.getEnchanter(), ObjectiveType.ENCHANT_ITEMS, type, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        Material type = event.getTrade().getResult().getType();
        add(event.getPlayer(), ObjectiveType.TRADE, type, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onXp(PlayerExpChangeEvent event) {
        goals().progress(event.getPlayer(), ObjectiveType.EARN_XP, goal -> true, event.getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStatistic(PlayerStatisticIncrementEvent event) {
        if (!goals().isTracking(ObjectiveType.TRAVEL_BLOCKS)) return;
        Statistic statistic = event.getStatistic();
        if (!statistic.getKey().getKey().endsWith("_one_cm")) return;
        goals().travel(event.getPlayer(), statistic, (long) event.getNewValue() - event.getPreviousValue());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getBars().join(player);
        // a bit later so the reward messages dont get lost in the join spam
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) goals().deliverPending(player);
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getActionBar().forget(event.getPlayer().getUniqueId());
    }
}
