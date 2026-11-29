package com.flightring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import java.util.Optional;

/**
 * 云上村庄的结构类型：用**生成器自己的噪声**算高度，把 jigsaw 村庄钉在云柱顶上。
 * <p>
 * 为什么不用原版 jigsaw + {@code project_start_to_heightmap}：
 * 结构在 {@code STRUCTURE_STARTS} 阶段就要算 Y，那时区块还没生成地形，高度图是空的；
 * 云维度又是斑块地形，于是村庄会落到 y≈-64 的虚空里（实测）。这里改成
 * {@link CloudChunkGenerator#columnTopY(int, int)} 直接算云柱顶，没有云的列直接跳过。
 */
public class CloudVillageStructure extends Structure {

    public static final com.mojang.serialization.MapCodec<CloudVillageStructure> CODEC =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
            Structure.settingsCodec(instance),
            ResourceKey.codec(Registries.TEMPLATE_POOL).fieldOf("start_pool")
                    .forGetter(s -> s.startPool),
            Codec.intRange(1, 20).optionalFieldOf("size", 6).forGetter(s -> s.size),
            net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance.CODEC
                    .optionalFieldOf("max_distance_from_center", new net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance(80, net.minecraft.world.level.Level.MAX_LEVEL_SIZE))
                    .forGetter(s -> s.maxDistanceFromCenter)
    ).apply(instance, CloudVillageStructure::new));

    private final ResourceKey<StructureTemplatePool> startPool;
    private final int size;
    private final net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance maxDistanceFromCenter;

    public CloudVillageStructure(StructureSettings settings, ResourceKey<StructureTemplatePool> startPool,
                                 int size, net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance maxDistanceFromCenter) {
        super(settings);
        this.startPool = startPool;
        this.size = size;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
    }

    @Override
    public Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        int x = chunkPos.getMiddleBlockX();
        int z = chunkPos.getMiddleBlockZ();

        int top = CloudChunkGenerator.columnTopY(x, z);
        if (top == Integer.MIN_VALUE) {
            return Optional.empty();      // 这一列没有云：不生成
        }

        // 26.x 的 RegistryAccess 用 lookupOrThrow，Registry 的 getOrThrow 来自 HolderLookup.RegistryLookup
        Holder<StructureTemplatePool> pool = context.registryAccess()
                .lookupOrThrow(Registries.TEMPLATE_POOL)
                .getOrThrow(startPool);

        BlockPos origin = new BlockPos(x, top + 1, z);
        return JigsawPlacement.addPieces(
                context,
                pool,
                Optional.empty(),
                this.size,
                origin,
                true,
                Optional.<Heightmap.Types>empty(),   // 高度已经自己算好
                this.maxDistanceFromCenter,
                PoolAliasLookup.EMPTY,
                DimensionPadding.ZERO,
                LiquidSettings.APPLY_WATERLOGGING);
    }

    @Override
    public StructureType<?> type() {
        return ModWorldGen.CLOUD_VILLAGE_TYPE.get();
    }
}
