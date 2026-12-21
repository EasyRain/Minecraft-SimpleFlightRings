package com.flightring;

import com.mojang.datafixers.util.Either;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.CompositeEntryBase;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

/**
 * Shared rules for the global chest loot modifiers ({@code simpleflightring:chest_loot}).
 *
 * <p>A loot table counts as a chest when either its id has a {@code chest} / {@code chests} path segment
 * (the same path convention Apotheosis uses, including modded tables whose JSON type is not
 * {@code minecraft:chest}) or it is declared with the chest loot context type.
 *
 * <p>A chest is "valuable" when its loot table can produce one of the valuable vanilla items: gold ingots /
 * gold blocks / golden apples, diamonds / diamond blocks, netherite (ingot, scrap, block) or equipment made
 * of gold, diamond or netherite. The check walks the live loot table (including nested tables), so it works
 * for modded chests without a hard-coded list of tables.
 */
public final class LootTableRules {

    private static final Field POOLS = findField(LootTable.class, "pools");
    private static final Field ENTRIES = findField(LootPool.class, "entries");
    private static final Field CHILDREN = findField(CompositeEntryBase.class, "children");
    private static final Field ITEM = findField(LootItem.class, "item");
    private static final Field CONTENTS = findField(NestedLootTable.class, "contents");

    /** Material items and other immediately valuable gold / diamond / netherite items. */
    private static final Set<String> VALUABLE_ITEMS = Set.of(
            "gold_ingot", "gold_block", "golden_apple", "enchanted_golden_apple",
            "diamond", "diamond_block",
            "netherite_ingot", "netherite_scrap", "netherite_block", "netherite_upgrade_smithing_template");

    /** Equipment tiers made of the three materials; suffixes cover both 1.21.1 and 26.x gear. */
    private static final List<String> EQUIPMENT_PREFIXES = List.of("golden", "diamond", "netherite");
    private static final List<String> EQUIPMENT_SUFFIXES = List.of(
            "_sword", "_pickaxe", "_axe", "_shovel", "_hoe",
            "_helmet", "_chestplate", "_leggings", "_boots",
            "_horse_armor", "_spear", "_nautilus_armor");

    private LootTableRules() {
    }

    /** True for requirement {@code false}: any chest. True for {@code true}: a chest with valuable gold/diamond/netherite loot. */
    public static boolean matches(LootContext context, boolean requireDiamond) {
        ResourceLocation id = context.getQueriedLootTableId();
        if (id == null) {
            return false;
        }
        LootTable table = resolve(context, id);
        if (!isChest(id, table) || table == null) {
            return !requireDiamond && isChest(id, table);
        }
        return !requireDiamond || canDropDiamond(table, context,
                Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static boolean isChest(ResourceLocation id, LootTable table) {
        if (table != null && table.getParamSet() == LootContextParamSets.CHEST) {
            return true;
        }
        for (String segment : id.getPath().split("/")) {
            if (segment.equals("chest") || segment.equals("chests")) {
                return true;
            }
        }
        return false;
    }

    private static LootTable resolve(LootContext context, ResourceLocation id) {
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, id);
        Optional<Holder.Reference<LootTable>> holder = context.getResolver().get(Registries.LOOT_TABLE, key);
        return holder.map(Holder.Reference::value).orElse(null);
    }

    @SuppressWarnings("unchecked")
    private static boolean canDropDiamond(LootTable table, LootContext context, Set<LootTable> visited) {
        if (!visited.add(table)) {
            return false;
        }
        List<LootPool> pools = (List<LootPool>) read(POOLS, table);
        if (pools == null) {
            return false;
        }
        for (LootPool pool : pools) {
            List<LootPoolEntryContainer> entries = (List<LootPoolEntryContainer>) read(ENTRIES, pool);
            if (entries == null) {
                continue;
            }
            for (LootPoolEntryContainer entry : entries) {
                if (entryCanDropDiamond(entry, context, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static boolean entryCanDropDiamond(LootPoolEntryContainer entry, LootContext context,
                                               Set<LootTable> visited) {
        if (entry instanceof LootItem) {
            Holder<Item> holder = (Holder<Item>) read(ITEM, entry);
            if (holder == null) {
                return false;
            }
            Item item = holder.value();
            return isValuableItem(item);
        }
        if (entry instanceof CompositeEntryBase) {
            List<LootPoolEntryContainer> children = (List<LootPoolEntryContainer>) read(CHILDREN, entry);
            if (children == null) {
                return false;
            }
            for (LootPoolEntryContainer child : children) {
                if (entryCanDropDiamond(child, context, visited)) {
                    return true;
                }
            }
            return false;
        }
        if (entry instanceof NestedLootTable) {
            Either<ResourceKey<LootTable>, LootTable> contents =
                    (Either<ResourceKey<LootTable>, LootTable>) read(CONTENTS, entry);
            if (contents == null) {
                return false;
            }
            if (contents.left().isPresent()) {
                ResourceKey<LootTable> key = contents.left().get();
                LootTable nested = resolve(context, key.location());
                return nested != null && canDropDiamond(nested, context, visited);
            }
            return contents.right().map(nested -> canDropDiamond(nested, context, visited)).orElse(false);
        }
        return false;
    }

    private static boolean isValuableItem(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (!"minecraft".equals(id.getNamespace())) {
            return false;
        }
        String path = id.getPath();
        if (VALUABLE_ITEMS.contains(path)) {
            return true;
        }
        for (String prefix : EQUIPMENT_PREFIXES) {
            if (!path.startsWith(prefix + "_")) {
                continue;
            }
            for (String suffix : EQUIPMENT_SUFFIXES) {
                if (path.endsWith(suffix)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Object read(Field field, Object target) {
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            FlightRingMod.LOGGER.error("[FlightRing] Cannot inspect loot table field {}.{} - valuable-chest detection disabled",
                    type.getName(), name, e);
            return null;
        }
    }
}
