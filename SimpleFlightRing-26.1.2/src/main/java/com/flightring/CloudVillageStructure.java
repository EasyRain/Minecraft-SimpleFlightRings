package com.flightring;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 云上村庄的结构类型：**先装配、后选址**（assemble-then-place），三步走：
 * <ol>
 *   <li><b>装配</b>：先在一个临时高度上把整个 jigsaw 村庄完整拼出来。
 *       所有池元素都是 {@code rigid}、又不传高度图，jigsaw 装配只做
 *       <b>相对定位</b>，拼出来的形状与最终停在哪一层无关；</li>
 *   <li><b>选址</b>：用 {@link CloudChunkGenerator#columnTopY(int, int)} 对
 *       村庄的<b>实际足迹</b>做地毯式采样（不再只看区块中心一个点），
 *       按覆盖率（够不够大一块云面）、平整度（会不会一半悬空一半深埋）
 *       决定留用或放弃，再取<b>中位数</b>地表作为锚点；</li>
 *   <li><b>落位</b>：把整个村庄均匀平移到锚点（等价于直接在锚点高度装配），
 *       再补一个 {@link CloudFoundationPiece} 地基件：填坑（浮空楼层下面
 *       填出云台）+ 削顶（高出地基面的鼓包削平）。</li>
 * </ol>
 * 为什么不用原版 jigsaw + {@code project_start_to_heightmap}：
 * 结构在 {@code STRUCTURE_STARTS} 阶段就要算 Y，那时区块还没生成地形，高度图是空的；
 * 云维度又是斑块地形，于是村庄会落到 y≈-64 的虚空里（实测）。
 * <p>
 * 2026-11-29 的前一版只看区块中心一个点的高度就拍板，结果村庄"完全平铺不看高度"：
 * 岛面有起伏时，一半建筑悬空、一半直接嵌进地里。现在按足迹统计选址 + 地基件兜底。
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

    /** jigsaw 先在这个临时高度上装配（必须在云带高度带内、又离世界顶够远，装配时的包围盒才不会被世界边界裁剪）。 */
    private static final int PROVISIONAL_Y = 196;
    /** 足迹内采到云柱的占比低于此值 → 没有足够大的云面，放弃这个点（比生成一个半悬空的村庄好）。 */
    private static final double MIN_COVERAGE = 0.70;
    /** 足迹内地表最高-最低超过此值 → 地面太陡，放弃（避免一半悬空一半深埋）。 */
    private static final int MAX_ROUGHNESS = 14;
    /** 锚点（村庄地基面）上限：锚点 + 建筑高度 + 地基件还要留在世界内（世界顶 y=319）。 */
    private static final int MAX_ANCHOR_Y = 298;
    /** 足迹采样密度：最多约 41×41 个采样点。 */
    private static final int MAX_SAMPLES_PER_AXIS = 40;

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

        // 便宜的门槛：区块中心那一列没云，就不必白跑一次完整装配
        if (CloudChunkGenerator.columnTopY(x, z) == CloudChunkGenerator.NO_SURFACE) {
            return Optional.empty();
        }

        // 26.x 的 RegistryAccess 用 lookupOrThrow，Registry 的 getOrThrow 来自 HolderLookup.RegistryLookup
        Holder<StructureTemplatePool> pool = context.registryAccess()
                .lookupOrThrow(Registries.TEMPLATE_POOL)
                .getOrThrow(startPool);

        // ---- 第一步：在临时高度上把村庄完整拼出来（形状与绝对 Y 无关，见类注释）----
        Optional<Structure.GenerationStub> assembled = JigsawPlacement.addPieces(
                context,
                pool,
                Optional.empty(),
                this.size,
                new BlockPos(x, PROVISIONAL_Y, z),
                true,
                Optional.<Heightmap.Types>empty(),
                this.maxDistanceFromCenter,
                PoolAliasLookup.EMPTY,
                DimensionPadding.ZERO,
                LiquidSettings.APPLY_WATERLOGGING);
        if (assembled.isEmpty()) {
            return Optional.empty();
        }
        // ★ getPiecesBuilder() 每次调用都会把整棵 jigsaw 树重新装配一遍（递归装配发生在
        //   consumer 里，且随机序列会被消耗）——只能调用这一次，之后复用这个 builder。
        StructurePiecesBuilder builder = assembled.get().getPiecesBuilder();
        List<StructurePiece> jigsawPieces = builder.build().pieces();
        if (jigsawPieces.isEmpty()) {
            return Optional.empty();
        }

        // ---- 第二步：对村庄的真实足迹做地毯式采样，统计这地方的云面 ----
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (StructurePiece piece : jigsawPieces) {
            BoundingBox b = piece.getBoundingBox();
            minX = Math.min(minX, b.minX());
            maxX = Math.max(maxX, b.maxX());
            minZ = Math.min(minZ, b.minZ());
            maxZ = Math.max(maxZ, b.maxZ());
        }

        int step = Math.max(3, (Math.max(maxX - minX, maxZ - minZ) + MAX_SAMPLES_PER_AXIS - 1) / MAX_SAMPLES_PER_AXIS);
        List<Integer> tops = new ArrayList<>();
        int total = 0;
        for (int sx = minX; sx <= maxX; sx += step) {
            for (int sz = minZ; sz <= maxZ; sz += step) {
                total++;
                int top = CloudChunkGenerator.columnTopY(sx, sz);
                if (top != CloudChunkGenerator.NO_SURFACE) {
                    tops.add(top);
                }
            }
        }
        if (tops.isEmpty() || (double) tops.size() / total < MIN_COVERAGE) {
            return Optional.empty();          // 云面不够大：宁可不生成
        }
        Collections.sort(tops);
        if (tops.get(tops.size() - 1) - tops.get(0) > MAX_ROUGHNESS) {
            return Optional.empty();          // 太陡：一半悬空一半埋地里，宁可不生成
        }
        int anchor = tops.get(tops.size() / 2);   // 中位数：对洞口/凸起这类离群值不敏感
        if (anchor > MAX_ANCHOR_Y) {
            return Optional.empty();          // 太高：村庄顶层会伸出世界外
        }

        // ---- 第三步：整村平移到锚点，再垫地基 ----
        builder.offsetPiecesVertically((anchor + 1) - PROVISIONAL_Y);

        // 地基件放在 pieces 列表第一位：postProcess 按顺序执行，先削/填地形，再放建筑
        //（反过来会把建筑自己的"地面方块"当成云削掉）。
        StructurePiecesBuilder placed = new StructurePiecesBuilder();
        placed.addPiece(new CloudFoundationPiece(minX, minZ, maxX, maxZ, anchor));
        jigsawPieces.forEach(placed::addPiece);

        return Optional.of(new Structure.GenerationStub(
                new BlockPos(x, anchor + 1, z), Either.right(placed)));
    }

    @Override
    public StructureType<?> type() {
        return ModWorldGen.CLOUD_VILLAGE_TYPE.get();
    }
}
