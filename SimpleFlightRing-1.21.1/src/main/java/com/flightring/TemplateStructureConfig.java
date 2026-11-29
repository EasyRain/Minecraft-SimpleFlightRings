package com.flightring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Optional;

/**
 * 「按结构模板生成」的通用配置（{@link TemplateStructureFeature}）。
 * <p>
 * 有了它，新增一个结构只要：① 在游戏里用结构方块搭好并导出 NBT 放进
 * {@code data/simpleflightring/structure/}；② 写一个 configured_feature JSON
 * 指过来；③ 在 placed_feature / biome_modifier 里决定生成位置和稀有度。**不用再改 Java**。
 *
 * @param template       结构模板 id（对应 {@code data/<ns>/structure/<path>.nbt}）
 * @param randomRotation 是否随机绕 Y 轴旋转 0/90/180/270
 * @param requireAir     是否要求生成点必须是空气（云上结构防止贴在山顶/树冠上）
 * @param lootTable      可选：放置后给模板里的所有箱子挂上这个战利品表
 */
public record TemplateStructureConfig(
        ResourceLocation template,
        boolean randomRotation,
        boolean requireAir,
        Optional<ResourceKey<LootTable>> lootTable) implements FeatureConfiguration {

    public static final Codec<TemplateStructureConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("template").forGetter(TemplateStructureConfig::template),
            Codec.BOOL.optionalFieldOf("random_rotation", true).forGetter(TemplateStructureConfig::randomRotation),
            Codec.BOOL.optionalFieldOf("require_air", true).forGetter(TemplateStructureConfig::requireAir),
            ResourceKey.codec(Registries.LOOT_TABLE).optionalFieldOf("loot_table")
                    .forGetter(TemplateStructureConfig::lootTable)
    ).apply(instance, TemplateStructureConfig::new));
}
