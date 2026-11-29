package com.flightring;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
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
 * 云上村庄的结构类型：**选址 → 装配 → 复核 → 落位**，四步走：
 * <ol>
 *   <li><b>找锚点</b>：random_spread 每个格子只掷一次骰子（每 spacing² 区块选 1 个区块），
 *       而云维度大部分区块根本没有云 —— 所以把选中区块当<b>搜索起点</b>，
 *       按 16 格步长向外一圈圈找最近的云柱顶（最多 {@link #SEARCH_RADIUS} 格、4 个候选）；
 *   <li><b>装配</b>：在候选锚点<b>真实的云面高度</b>上直接拼 jigsaw（全 rigid 池 +
 *       不传高度图，装配只做相对定位），起点件的地面自然落在 seedTop+1；</li>
 *   <li><b>复核</b>：对拼好村庄的<b>实际足迹</b>做地毯式采样
 *       （{@link CloudChunkGenerator#columnTopY}），按覆盖率与平整度决定去留，
 *       取<b>中位数</b>地表做锚点（抗洞口/鼓包离群值）；不合格就换下一个候选；</li>
 *   <li><b>落位</b>：整村平移到锚点（垂直 offset 而已），再补一个
 *       {@link CloudFoundationPiece} 地基件：填坑（浮空楼层下面填云台）+ 削顶（鼓包削平）。</li>
 * </ol>
 * 为什么不用原版 jigsaw + {@code project_start_to_heightmap}：
 * 结构在 {@code STRUCTURE_STARTS} 阶段就要算 Y，那时区块还没生成地形，高度图是空的；
 * 云维度又是斑块地形，村庄会落到 y≈-64 的虚空里（实测）。
 * <p>
 * 为什么搜索半径封顶 48：结构引用的登记窗口只有起点区块 ±8 区块
 * （{@code ChunkGenerator#createReferences} 扫 [c-8, c+8]），村庄件水平延展
 * ≤ max_distance_from_center(80) + 搜索偏移，再远边缘建筑会因缺引用不生成。
 * <p>
 * 2026-11-29 的前一版只看区块中心一个点：岛面有坡时一半建筑悬空、一半嵌进地里，
 * 且约 80% 的候选点因没云直接报废（实测每格落村率仅 1-2%，几十公里一个村）。
 */
public class CloudVillageStructure extends Structure {

    /** 锚点搜索步长（格）。 */
    private static final int SEARCH_STEP = 16;
    /** 锚点搜索半径默认值（格）。受结构引用窗口限制，封顶 48。 */
    private static final int SEARCH_RADIUS = 48;
    /** 候选锚点之间的最小间隔（格）：太近的候选足迹几乎一样，白试。 */
    private static final int CANDIDATE_SEPARATION = 24;
    /** 最多尝试几个候选锚点。 */
    private static final int MAX_CANDIDATES = 4;
    /** 默认：足迹内采到云柱的占比下限（云面够不够大）。 */
    private static final double MIN_COVERAGE = 0.70;
    /** 默认：足迹内地表最高-最低的上限（一半悬空一半深埋就不要）。 */
    private static final int MAX_ROUGHNESS = 24;
    /** 足迹采样密度：每轴最多约 41 个采样点。 */
    private static final int MAX_SAMPLES_PER_AXIS = 40;
    /** 锚点（村庄地基面）上限：锚点 + 地基件削高(24) + 建筑高度都要留在世界内（世界顶 y=319）。 */
    private static final int MAX_ANCHOR_Y = 292;

    public static final com.mojang.serialization.MapCodec<CloudVillageStructure> CODEC =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
            Structure.settingsCodec(instance),
            ResourceKey.codec(Registries.TEMPLATE_POOL).fieldOf("start_pool")
                    .forGetter(s -> s.startPool),
            Codec.intRange(1, 20).optionalFieldOf("size", 6).forGetter(s -> s.size),
            net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance.CODEC
                    .optionalFieldOf("max_distance_from_center", new net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance(80, net.minecraft.world.level.Level.MAX_LEVEL_SIZE))
                    .forGetter(s -> s.maxDistanceFromCenter),
            // 锚点搜索半径：封顶 48（结构引用窗口只有起点区块 ±8，见类注释）
            Codec.intRange(0, 48).optionalFieldOf("search_radius", SEARCH_RADIUS)
                    .forGetter(s -> s.searchRadius),
            Codec.doubleRange(0.25, 1.0).optionalFieldOf("min_coverage", MIN_COVERAGE)
                    .forGetter(s -> s.minCoverage),
            // 高差上限必须 ≤ 地基件的填/削能力（CloudFoundationPiece 24 格）
            Codec.intRange(2, 24).optionalFieldOf("max_roughness", MAX_ROUGHNESS)
                    .forGetter(s -> s.maxRoughness)
    ).apply(instance, CloudVillageStructure::new));


    private final ResourceKey<StructureTemplatePool> startPool;
    private final int size;
    private final net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance maxDistanceFromCenter;
    private final int searchRadius;
    private final double minCoverage;
    private final int maxRoughness;

    public CloudVillageStructure(StructureSettings settings, ResourceKey<StructureTemplatePool> startPool,
                                 int size, net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance maxDistanceFromCenter,
                                 int searchRadius, double minCoverage, int maxRoughness) {
        super(settings);
        this.startPool = startPool;
        this.size = size;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
        this.searchRadius = searchRadius;
        this.minCoverage = minCoverage;
        this.maxRoughness = maxRoughness;
    }

    @Override
    public Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        int cx = chunkPos.getMiddleBlockX();
        int cz = chunkPos.getMiddleBlockZ();

        // 26.x 的 RegistryAccess 用 lookupOrThrow，Registry 的 getOrThrow 来自 HolderLookup.RegistryLookup
        Holder<StructureTemplatePool> pool = context.registryAccess()
                .lookupOrThrow(Registries.TEMPLATE_POOL)
                .getOrThrow(startPool);

        // ---- 第一步：从选中区块向外找候选锚点（最近的云柱顶，生物群系合格）----
        List<int[]> candidates = findCandidates(context, cx, cz);
        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        for (int[] candidate : candidates) {
            int ax = candidate[0];
            int az = candidate[1];
            int seedTop = candidate[2];

            // ---- 第二步：在候选点真实云面高度上装配（起件地面 = seedTop+1）----
            Optional<Structure.GenerationStub> assembled = JigsawPlacement.addPieces(
                    context,
                    pool,
                    Optional.empty(),
                    this.size,
                    new BlockPos(ax, seedTop + 1, az),
                    true,
                    Optional.<Heightmap.Types>empty(),
                    this.maxDistanceFromCenter,
                    PoolAliasLookup.EMPTY,
                    DimensionPadding.ZERO,
                    LiquidSettings.APPLY_WATERLOGGING);
            if (assembled.isEmpty()) {
                continue;
            }
            // ★ getPiecesBuilder() 对 consumer 型 stub 每次调用都会重新装配一遍（随机序列
            //   会被消耗，第二次结果完全不同）——只能调用这一次，之后复用这个 builder。
            StructurePiecesBuilder builder = assembled.get().getPiecesBuilder();
            List<StructurePiece> pieces = builder.build().pieces();
            if (pieces.isEmpty()) {
                continue;
            }

            // ---- 第三步：对村庄实际足迹复核（覆盖率 / 平整度 / 中位数锚点）----
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
            int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (StructurePiece piece : pieces) {
                BoundingBox b = piece.getBoundingBox();
                minX = Math.min(minX, b.minX());
                maxX = Math.max(maxX, b.maxX());
                minZ = Math.min(minZ, b.minZ());
                maxZ = Math.max(maxZ, b.maxZ());
            }

            int step = Math.max(3, (Math.max(maxX - minX, maxZ - minZ) + MAX_SAMPLES_PER_AXIS - 1)
                    / MAX_SAMPLES_PER_AXIS);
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
            if (tops.isEmpty() || (double) tops.size() / total < this.minCoverage) {
                continue;                  // 云面不够大：换下一个候选
            }
            Collections.sort(tops);
            if (tops.get(tops.size() - 1) - tops.get(0) > this.maxRoughness) {
                continue;                  // 太陡：一半悬空一半埋地里，换下一个候选
            }
            int anchor = tops.get(tops.size() / 2);
            if (anchor > MAX_ANCHOR_Y) {
                continue;                  // 太高：村庄顶层/地基件会伸出世界外
            }

            // ---- 第四步：整村平移到锚点，垫地基，返回 ----
            builder.offsetPiecesVertically(anchor - seedTop);

            // 地基件放在 pieces 列表第一位：postProcess 按顺序执行，先削/填地形，再放建筑
            //（反过来会把建筑自己的"地面方块"当成云削掉）。
            StructurePiecesBuilder placed = new StructurePiecesBuilder();
            placed.addPiece(new CloudFoundationPiece(minX, minZ, maxX, maxZ, anchor));
            pieces.forEach(placed::addPiece);

            return Optional.of(new Structure.GenerationStub(
                    new BlockPos(ax, anchor + 1, az), Either.right(placed)));
        }
        return Optional.empty();
    }

    /**
     * 从区块中心向外一圈圈找最近的云柱顶作为候选锚点。
     * <p>
     * 同时把生物群系不合格的列直接滤掉（雷暴群系故意不进 has_structure/cloud_village
     * 标签）——{@code findValidGenerationPoint} 最后还会按锚点位置复核一次群系，
     * 这里先滤免得白装配一场。返回的候选按发现顺序（大致按距离）排列。
     */
    private List<int[]> findCandidates(Structure.GenerationContext context, int cx, int cz) {
        List<int[]> found = new ArrayList<>();
        int rings = this.searchRadius / SEARCH_STEP;
        outer:
        for (int r = 0; r <= rings; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;          // 只扫当前这一圈
                    }
                    int x = cx + dx * SEARCH_STEP;
                    int z = cz + dz * SEARCH_STEP;
                    int top = CloudChunkGenerator.columnTopY(x, z);
                    if (top == CloudChunkGenerator.NO_SURFACE) {
                        continue;
                    }
                    boolean tooClose = false;
                    for (int[] f : found) {
                        if (Math.abs(f[0] - x) < CANDIDATE_SEPARATION
                                && Math.abs(f[1] - z) < CANDIDATE_SEPARATION) {
                            tooClose = true;
                            break;
                        }
                    }
                    if (tooClose) {
                        continue;
                    }
                    Holder<Biome> biome = context.biomeSource().getNoiseBiome(
                            QuartPos.fromBlock(x), QuartPos.fromBlock(top + 1), QuartPos.fromBlock(z),
                            context.randomState().sampler());
                    if (!context.validBiome().test(biome)) {
                        continue;
                    }
                    found.add(new int[]{x, z, top});
                    if (found.size() >= MAX_CANDIDATES) {
                        break outer;
                    }
                }
            }
        }
        return found;
    }

    @Override
    public StructureType<?> type() {
        return ModWorldGen.CLOUD_VILLAGE_TYPE.get();
    }
}
