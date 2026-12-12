package me.ichiban.servergoals.goal;

import java.util.Locale;

public enum ObjectiveType {
    BREAK_BLOCKS, PLACE_BLOCKS, HARVEST_CROPS, KILL_MOBS, BREED_ANIMALS,
    // these go by the item you get, not the block or the recipe
    FISH, CRAFT_ITEMS, SMELT_ITEMS, ENCHANT_ITEMS, TRADE,
    // the targets of this one are statistics, like SWIM_ONE_CM
    TRAVEL_BLOCKS, EARN_XP, PLAYTIME_MINUTES,
    // only moves with the api or /servergoals admin
    CUSTOM;

    public enum Subject {
        BLOCK, ITEM, ENTITY, STATISTIC, NONE
    }

    public Subject getSubject() {
        return switch (this) {
            case BREAK_BLOCKS, PLACE_BLOCKS, HARVEST_CROPS -> Subject.BLOCK;
            case FISH, CRAFT_ITEMS, SMELT_ITEMS, ENCHANT_ITEMS, TRADE -> Subject.ITEM;
            case KILL_MOBS, BREED_ANIMALS -> Subject.ENTITY;
            case TRAVEL_BLOCKS -> Subject.STATISTIC;
            case EARN_XP, PLAYTIME_MINUTES, CUSTOM -> Subject.NONE;
        };
    }

    public String getKey() { return name().toLowerCase(Locale.ROOT); }

    public static ObjectiveType fromKey(String key) {
        if (key == null) return null;
        try {
            return valueOf(key.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
