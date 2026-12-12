package me.ichiban.servergoals.goal;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Statistic;
import org.bukkit.Tag;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

// objective.targets, so which blocks, items, mobs or movement count
// empty means everything counts, except for travel, there its only moving on foot and swimming
public final class Targets {

    private static final Set<Statistic> DEFAULT_TRAVEL = Set.of(Statistic.WALK_ONE_CM, Statistic.SPRINT_ONE_CM,
            Statistic.CROUCH_ONE_CM, Statistic.SWIM_ONE_CM, Statistic.WALK_ON_WATER_ONE_CM,
            Statistic.WALK_UNDER_WATER_ONE_CM);

    private final boolean any;
    private final Set<Material> materials;
    private final Set<EntityType> entities;
    private final boolean hostile;
    private final boolean animals;
    private final Set<Statistic> statistics;

    private Targets(boolean any, Set<Material> materials, Set<EntityType> entities, boolean hostile, boolean animals,
            Set<Statistic> statistics) {
        this.any = any;
        this.materials = Set.copyOf(materials);
        this.entities = Set.copyOf(entities);
        this.hostile = hostile;
        this.animals = animals;
        this.statistics = Set.copyOf(statistics);
    }

    public static Targets anything() {
        return new Targets(true, Set.of(), Set.of(), false, false, DEFAULT_TRAVEL);
    }

    public boolean matches(Material material) {
        return any || materials.contains(material);
    }

    public boolean matches(Entity entity) {
        return any || entities.contains(entity.getType()) || (hostile && entity instanceof Enemy)
                || (animals && entity instanceof Animals);
    }

    public boolean matches(Statistic statistic) {
        return statistics.contains(statistic);
    }

    public boolean isAnything() { return any; }

    public static Targets parse(ObjectiveType type, List<String> raw, Consumer<String> warn) {
        if (type.getSubject() == ObjectiveType.Subject.STATISTIC) {
            Set<Statistic> stats = new HashSet<>();
            for (String name : raw) {
                Statistic stat = Registry.STATISTIC.get(NamespacedKey.minecraft(name.trim().toLowerCase(Locale.ROOT)));
                if (stat == null) warn.accept("'" + name + "' isn't a movement statistic (like WALK_ONE_CM)");
                else
                    stats.add(stat);
            }
            return new Targets(false, Set.of(), Set.of(), false, false, stats.isEmpty() ? DEFAULT_TRAVEL : stats);
        }
        if (raw.isEmpty() || type.getSubject() == ObjectiveType.Subject.NONE) return anything();

        Set<Material> materials = new HashSet<>();
        Set<EntityType> entities = new HashSet<>();
        boolean hostile = false;
        boolean animals = false;
        for (String entry : raw) {
            String name = entry.trim();
            if (name.equals("*") || name.equalsIgnoreCase("ANY")) return anything();
            switch (type.getSubject()) {
                case ENTITY -> {
                    if (name.equalsIgnoreCase("HOSTILE")) hostile = true;
                    else if (name.equalsIgnoreCase("ANIMAL") || name.equalsIgnoreCase("ANIMALS")) animals = true;
                    else if (name.startsWith("#")) {
                        Tag<EntityType> tag = tag(Tag.REGISTRY_ENTITY_TYPES, name, EntityType.class);
                        if (tag == null) warn.accept("there's no mob tag " + name);
                        else
                            entities.addAll(tag.getValues());
                    } else {
                        EntityType mob = Registry.ENTITY_TYPE.get(key(name));
                        if (mob == null) warn.accept("'" + name + "' isn't a mob");
                        else
                            entities.add(mob);
                    }
                }
                case BLOCK, ITEM -> {
                    if (name.startsWith("#")) {
                        Tag<Material> tag = type.getSubject() == ObjectiveType.Subject.BLOCK
                                ? tag(Tag.REGISTRY_BLOCKS, name, Material.class)
                                : first(tag(Tag.REGISTRY_ITEMS, name, Material.class),
                                        tag(Tag.REGISTRY_BLOCKS, name, Material.class));
                        if (tag == null)
                            warn.accept("there's no "
                                    + (type.getSubject() == ObjectiveType.Subject.BLOCK ? "block" : "item") + " tag "
                                    + name);
                        else
                            materials.addAll(tag.getValues());
                    } else {
                        Material material = Material.matchMaterial(name);
                        if (material == null) warn.accept("'" + name + "' isn't a block or item");
                        else
                            materials.add(material);
                    }
                }
                default -> {
                }
            }
        }
        if (materials.isEmpty() && entities.isEmpty() && !hostile && !animals) {
            warn.accept("none of the targets are valid, so nothing would count. Using: anything");
            return anything();
        }
        return new Targets(false, materials, entities, hostile, animals, Set.of());
    }

    private static NamespacedKey key(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        NamespacedKey key = NamespacedKey.fromString(lower);
        return key != null ? key : NamespacedKey.minecraft(lower);
    }

    private static <T extends org.bukkit.Keyed> Tag<T> tag(String registry, String name, Class<T> type) {
        NamespacedKey key = NamespacedKey.fromString(name.substring(1).toLowerCase(Locale.ROOT));
        return key == null ? null : Bukkit.getTag(registry, key, type);
    }

    private static <T> T first(T a, T b) {
        return a != null ? a : b;
    }
}
