package me.ichiban.servergoals.menu;

import com.google.common.collect.ArrayListMultimap;
import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.config.Messages;
import me.ichiban.servergoals.display.GoalText;
import me.ichiban.servergoals.goal.GoalDefinition;
import me.ichiban.servergoals.goal.PastGoal;
import me.ichiban.servergoals.goal.RunningGoal;
import me.ichiban.servergoals.util.Durations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// Main (5 rows)                  Top helpers (5 rows)
// . . . . * . . . .              . . . . G . . . .
// . . . . . . . . .              . . . . . . . . .
// . . [running goals] . .        . . 1 2 3 4 5 . .
// . . . . R . . . .              . . 6 7 8 9 10 . .
// . [recent results] .           < . . . Y . . . .
//
// * info, R title of the recent results, G the goal, Y you, < back, . glass
public final class GoalsMenu implements InventoryHolder {

    public enum Kind {
        MAIN, TOP
    }

    private static final int[] TOP_SLOTS = {20, 21, 22, 23, 24, 29, 30, 31, 32, 33};
    static final int BACK_SLOT = 36;

    private final Kind kind;
    private final Map<Integer, String> goalSlots = new HashMap<>();
    private Inventory inventory;

    private GoalsMenu(Kind kind) {
        this.kind = kind;
    }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }

    public Kind getKind() { return kind; }

    public String goalAt(int slot) {
        return goalSlots.get(slot);
    }

    // the goals menu thats open in this view, null if its some other menu
    public static GoalsMenu openFor(InventoryView view) {
        Inventory top = view.getTopInventory();
        // MockBukkit has no top inventory when nothing is open, and no getHolder(false)
        if (top == null) return null;
        InventoryHolder holder;
        try {
            holder = top.getHolder(false); // paper doesnt copy the block state then
        } catch (RuntimeException e) {
            holder = top.getHolder();
        }
        return holder instanceof GoalsMenu menu ? menu : null;
    }

    public static void openMain(ServerGoals plugin, Player viewer) {
        Messages m = plugin.getMessages();
        GoalsMenu menu = new GoalsMenu(Kind.MAIN);
        Inventory inv = Bukkit.createInventory(menu, 45, m.get("menus.main-title"));
        menu.inventory = inv;
        fill(inv);
        inv.setItem(4, item(Material.NETHER_STAR, m.itemLine("menus.header-name"), m.itemLines("menus.header-lore")));

        Instant now = plugin.getGoals().now();
        List<RunningGoal> running = plugin.getGoals().running();
        if (running.isEmpty()) {
            Optional<Instant> next = plugin.getGoals().nextStart();
            List<Component> lore = next.isPresent()
                    ? m.itemLines("menus.none-lore",
                            Placeholder.unparsed("time_left", Durations.format(Duration.between(now, next.get()))))
                    : m.itemLines("menus.none-lore-manual");
            inv.setItem(22, item(Material.CLOCK, m.itemLine("menus.none-name"), lore));
        } else {
            int[] slots = centered(18, Math.min(running.size(), 9));
            for (int i = 0; i < slots.length; i++) {
                RunningGoal goal = running.get(i);
                inv.setItem(slots[i], goalItem(plugin, goal, viewer.getUniqueId(), now));
                menu.goalSlots.put(slots[i], goal.getId());
            }
        }

        List<PastGoal> history = plugin.getGoals().getHistory();
        if (!history.isEmpty()) {
            inv.setItem(31, item(Material.WRITABLE_BOOK, m.itemLine("menus.history-header-name"), List.of()));
            int[] slots = centered(36, Math.min(history.size(), 7));
            for (int i = 0; i < slots.length; i++)
                inv.setItem(slots[i], historyItem(plugin, history.get(i)));
        }
        viewer.openInventory(inv);
    }

    private static ItemStack goalItem(ServerGoals plugin, RunningGoal goal, UUID viewer, Instant now) {
        Messages m = plugin.getMessages();
        GoalDefinition def = goal.getDefinition();
        int rank = goal.rank(viewer);
        TagResolver tags = TagResolver.resolver(GoalText.tags(m, goal, now),
                Placeholder.unparsed("contribution", GoalText.number(goal.contribution(viewer))),
                Placeholder.component("rank",
                        rank > 0
                                ? m.get("menus.rank", Placeholder.unparsed("rank", String.valueOf(rank)))
                                : m.get("menus.no-rank")));
        List<Component> lore = new ArrayList<>();
        for (String line : def.description())
            lore.add(Messages.noItalic(m.parse(line)));
        if (!def.description().isEmpty()) lore.add(Component.empty());
        lore.addAll(m.itemLines("menus.goal-lore", tags));
        if (!def.milestones().isEmpty()) {
            lore.add(Component.empty());
            lore.add(m.itemLine("menus.milestones-header"));
            for (GoalDefinition.Milestone ms : def.milestones()) {
                lore.add(m.itemLine(goal.reached(ms.percent()) ? "menus.milestone-reached" : "menus.milestone-open",
                        Placeholder.unparsed("percent", String.valueOf(ms.percent()))));
            }
        }
        lore.add(Component.empty());
        lore.add(m.itemLine("menus.click-for-top"));
        return item(def.icon(), Messages.noItalic(GoalText.name(m, def)), lore);
    }

    private static ItemStack historyItem(ServerGoals plugin, PastGoal h) {
        Messages m = plugin.getMessages();
        TagResolver tags = TagResolver.resolver(
                Placeholder.component("result",
                        m.get(h.completed() ? "menus.history-completed" : "menus.history-failed")),
                Placeholder.unparsed("progress", GoalText.number(h.total())),
                Placeholder.unparsed("target", GoalText.number(h.target())),
                Placeholder.unparsed("top", h.top().isEmpty() ? "-" : String.join(", ", h.top())));
        return item(h.icon(), Messages.noItalic(m.parse(h.name())), m.itemLines("menus.history-lore", tags));
    }

    public static void openTop(ServerGoals plugin, Player viewer, RunningGoal goal) {
        Messages m = plugin.getMessages();
        GoalsMenu menu = new GoalsMenu(Kind.TOP);
        Inventory inv = Bukkit.createInventory(menu, 45, m.get("menus.top-title"));
        menu.inventory = inv;
        fill(inv);
        GoalDefinition def = goal.getDefinition();
        inv.setItem(4, item(def.icon(), Messages.noItalic(GoalText.name(m, def)), m.itemLines("menus.goal-lore",
                TagResolver.resolver(GoalText.tags(m, goal, plugin.getGoals().now()),
                        Placeholder.unparsed("contribution", GoalText.number(goal.contribution(viewer.getUniqueId()))),
                        Placeholder.component("rank", Component.empty())))));

        String verb = GoalText.verb(m, def);
        List<Map.Entry<UUID, Long>> ranking = goal.ranking();
        for (int i = 0; i < Math.min(TOP_SLOTS.length, ranking.size()); i++) {
            UUID id = ranking.get(i).getKey();
            TagResolver tags = TagResolver.resolver(Placeholder.unparsed("rank", String.valueOf(i + 1)),
                    Placeholder.unparsed("player", goal.name(id)),
                    Placeholder.unparsed("contribution", GoalText.number(ranking.get(i).getValue())),
                    Placeholder.unparsed("verb", verb));
            inv.setItem(TOP_SLOTS[i],
                    head(id, m.itemLine("menus.top-entry-name", tags), m.itemLines("menus.top-entry-lore", tags)));
        }

        int rank = goal.rank(viewer.getUniqueId());
        TagResolver you = TagResolver.resolver(
                Placeholder.unparsed("contribution", GoalText.number(goal.contribution(viewer.getUniqueId()))),
                Placeholder.unparsed("verb", verb),
                Placeholder.component("rank",
                        rank > 0
                                ? m.get("menus.rank", Placeholder.unparsed("rank", String.valueOf(rank)))
                                : m.get("menus.no-rank")));
        inv.setItem(40, head(viewer.getUniqueId(), m.itemLine("menus.you-name"), m.itemLines("menus.you-lore", you)));
        inv.setItem(BACK_SLOT, item(Material.ARROW, m.itemLine("menus.back"), List.of()));
        viewer.openInventory(inv);
    }

    static int[] centered(int rowStart, int n) {
        int[] slots = new int[n];
        int first = rowStart + (9 - n) / 2;
        // with an even number leave the middle empty: 2 goals use slots 3 and 5, 4 use 1, 3, 5 and 7
        if (n % 2 == 0 && n <= 4) {
            int step = 2;
            first = rowStart + 4 - (n - 1);
            for (int i = 0; i < n; i++)
                slots[i] = first + i * step;
            return slots;
        }
        for (int i = 0; i < n; i++)
            slots[i] = first + i;
        return slots;
    }

    private static void fill(Inventory inv) {
        ItemStack glass = new ItemStack(Material.BLUE_STAINED_GLASS_PANE);
        glass.editMeta(meta -> meta.setHideTooltip(true));
        for (int i = 0; i < inv.getSize(); i++)
            inv.setItem(i, glass);
    }

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(lore);
            hideStats(meta);
        });
        return item;
    }

    private static ItemStack head(UUID owner, Component name, List<Component> lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        head.editMeta(SkullMeta.class, meta -> {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(owner));
            meta.displayName(name);
            meta.lore(lore);
        });
        return hideProfileLine(head);
    }

    // 1.21.9+ adds a "Dynamic" line to the tooltip of heads when the client loads the skin itself
    // tooltip_display can hide it (1.21.5+, data version 4325) but with the 1.21.1 api you only get
    // to it with UnsafeValues
    @SuppressWarnings("deprecation")
    private static ItemStack hideProfileLine(ItemStack head) {
        if (Bukkit.getUnsafe().getDataVersion() < 4325) return head;
        try {
            return Bukkit.getUnsafe().modifyItemStack(head, "[tooltip_display={hidden_components:[profile]}]");
        } catch (RuntimeException e) {
            // MockBukkit doesnt have modifyItemStack, its only for looks anyway
            return head;
        }
    }

    // tools as icons would show the "attack damage" lines
    private static void hideStats(ItemMeta meta) {
        try {
            meta.setAttributeModifiers(ArrayListMultimap.create());
        } catch (RuntimeException ignored) {
            // some test servers dont have this, the flag under it still helps
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
    }
}
