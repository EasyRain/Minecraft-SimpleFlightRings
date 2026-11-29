package com.flightring;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * 把云层相关的方块 / 流体桶挂进本模组的创造栏，并保证一个<b>固定的、按类别分组</b>的顺序。
 * <p>
 * 说明：环类物品（飞行环、破损环、核心、重铸石）由 {@link ModCreativeTabs} 的
 * {@code displayItems} 提供，排在最前面；这里的条目会追加在它们之后。
 * <p>
 * 用 {@link BuildCreativeModeTabContentsEvent} 而不是 {@code displayItems} 的原因见下：
 * 早期在 {@code displayItems} 里 {@code output.accept} 的云木方块始终不显示（{@code /give} 正常），
 * 换成这个事件后与注册顺序、建造时机都无关，最稳。
 * <p>
 * 排序原则：同族相邻、从"材料"到"建材变体"到"装饰/植物"到"功能方块"，流体桶放最后。
 */
@EventBusSubscriber(modid = FlightRingMod.MODID)
public final class CloudCreativeTabContents {

    private CloudCreativeTabContents() {
    }

    @SubscribeEvent
    public static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().equals(ModCreativeTabs.FLIGHT_RINGS.getKey())) {
            return;
        }

        // ── 1. 云块本体 ───────────────────────────────────────────────
        accept(event, ModItems.CLOUD_BLOCK_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_BLOCK_ITEM.get());

        // ── 2. 云石建材（厚云砖 + 云石的台阶/楼梯/墙）─────────────────
        accept(event, ModItems.THICK_CLOUD_BRICKS_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_BRICKS_SLAB_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_BRICKS_STAIRS_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_BRICKS_WALL_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_SLAB_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_STAIRS_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_WALL_ITEM.get());
        accept(event, ModItems.CLOUD_BLOCK_SLAB_ITEM.get());
        accept(event, ModItems.CLOUD_BLOCK_STAIRS_ITEM.get());
        accept(event, ModItems.CLOUD_BLOCK_WALL_ITEM.get());

        // ── 3. 云木：原木 / 去皮 / 木板 ───────────────────────────────
        accept(event, ModItems.CLOUD_LOG_ITEM.get());
        accept(event, ModItems.STRIPPED_CLOUD_LOG_ITEM.get());
        accept(event, ModItems.CLOUD_WOOD_ITEM.get());
        accept(event, ModItems.STRIPPED_CLOUD_WOOD_ITEM.get());
        accept(event, ModItems.CLOUD_PLANKS_ITEM.get());

        // ── 4. 云木建材变体 ───────────────────────────────────────────
        accept(event, ModItems.CLOUD_STAIRS_ITEM.get());
        accept(event, ModItems.CLOUD_SLAB_ITEM.get());
        accept(event, ModItems.CLOUD_FENCE_ITEM.get());
        accept(event, ModItems.CLOUD_FENCE_GATE_ITEM.get());
        accept(event, ModItems.CLOUD_DOOR_ITEM.get());
        accept(event, ModItems.CLOUD_TRAPDOOR_ITEM.get());
        accept(event, ModItems.CLOUD_BUTTON_ITEM.get());
        accept(event, ModItems.CLOUD_PRESSURE_PLATE_ITEM.get());
        accept(event, ModItems.CLOUD_SIGN_ITEM.get());
        accept(event, ModItems.CLOUD_HANGING_SIGN_ITEM.get());

        // ── 5. 植物 ──────────────────────────────────────────────────
        accept(event, ModItems.CLOUD_LEAVES_ITEM.get());
        accept(event, ModItems.CLOUD_SAPLING_ITEM.get());
        accept(event, ModItems.CLOUD_GRASS_ITEM.get());
        accept(event, ModItems.CLOUD_BLOOM_ITEM.get());
        accept(event, ModItems.AURORA_BLOOM_ITEM.get());
        accept(event, ModItems.SUNLIGHT_BLOOM_ITEM.get());

        // ── 6. 功能方块 ───────────────────────────────────────────────
        accept(event, ModItems.THICK_CLOUD_CHEST_ITEM.get());
        accept(event, ModItems.THICK_CLOUD_BED_ITEM.get());

        // ── 7. 流体桶 ─────────────────────────────────────────────────
        accept(event, ModItems.LIQUID_STARLIGHT_BUCKET.get());
    }

    private static void accept(BuildCreativeModeTabContentsEvent event, Item item) {
        event.accept(new ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }
}
