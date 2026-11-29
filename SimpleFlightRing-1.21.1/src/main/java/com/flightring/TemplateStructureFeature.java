package com.flightring;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * 通用的「按结构模板生成」特性 —— 结构内容全部来自结构方块导出的 NBT，
 * 代码只负责：取模板 → 随机朝向 → 按中心对齐放置 → 可选地给箱子挂战利品表。
 * <p>
 * 用法见 {@link TemplateStructureConfig}。云屿（cloud_islet）是第一个使用者。
 */
public class TemplateStructureFeature extends Feature<TemplateStructureConfig> {

    public TemplateStructureFeature(Codec<TemplateStructureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<TemplateStructureConfig> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        TemplateStructureConfig config = context.config();

        if (config.requireAir() && !level.isEmptyBlock(origin)) {
            return false;
        }

        StructureTemplateManager manager = level.getLevel().getServer().getStructureManager();
        StructureTemplate template = manager.get(config.template()).orElse(null);
        if (template == null) {
            return false;
        }

        Rotation rotation = config.randomRotation() ? Rotation.getRandom(random) : Rotation.NONE;
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);

        // 以模板水平中心为锚点：origin 就是结构的中心
        Vec3i size = template.getSize(rotation);
        BlockPos corner = origin.offset(-size.getX() / 2, 0, -size.getZ() / 2);

        if (!template.placeInWorld(level, corner, corner, settings, random, Block.UPDATE_CLIENTS)) {
            return false;
        }

        // 可选：把模板里的箱子都挂上同一个战利品表（模板里存的是空箱子，战利品表留在这里，
        // 以后调整战利品只要改代码/JSON，不用重做结构文件）
        if (config.lootTable().isPresent()) {
            ResourceKey<LootTable> key
                    = config.lootTable().get();
            for (BlockPos pos : BlockPos.betweenClosed(
                    corner,
                    corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                    // 1.21.1 的 API 是分开的两个方法（26.1.2 才有 setLootTable(key, seed) 合并版）
                    chest.setLootTable(key);
                    chest.setLootTableSeed(random.nextLong());
                }
            }
        }
        return true;
    }
}
