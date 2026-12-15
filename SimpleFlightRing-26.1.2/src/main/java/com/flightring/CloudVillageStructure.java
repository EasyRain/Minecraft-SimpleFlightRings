package com.flightring;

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
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 云上村庄的结构类型：**只管选址，不管落位**。
 * <p>
 * 落位交还给原版机制：房子池是 {@code rigid}（保持建筑形状），
 * 街道/终止件池是 {@code terrain_matching}（每段街道贴各自接口处的云面）⇒
 * 村庄有自然的高低起伏 —— 这正是数据驱动时代"选对地方时观感完美"的样子。
 * <p>
 * 本类要解决的只剩一个问题：**别把起点选到虚空里**。
 * <ol>
 *   <li>random_spread 每格只掷一次骰子（每 spacing² 区块选 1 个区块），而云维度
 *       大部分区块没云 ⇒ 把选中区块当<b>搜索起点</b>，16 格步长环形向外找最近的云柱顶
 *       （{@link #findCandidates}，半径封顶 {@code search_radius}）；</li>
 *   <li>对候选点做<b>名义足迹</b>预检（覆盖率 / 平整度，见 {@link #candidatePasses}），
 *       不合格换下一个候选；</li>
 *   <li>起点件钉在候选点的云面上（{@code origin=(ax, top+1, az)}），其余全部交给
 *       原版 jigsaw：rigid 房子按相对位置拼接、terrain_matching 街道经
 *       {@code getFirstFreeHeight} 查 {@link CloudChunkGenerator#getBaseHeight}（纯噪声，
 *       结构阶段就能算）贴地延伸。</li>
 * </ol>
 * 为什么不用 {@code project_start_to_heightmap}：结构在 STRUCTURE_STARTS 阶段读
 * 高度图时区块还没生成地形，高度图是空的（实测落虚空）；而本生成器的
 * {@link CloudChunkGenerator#getBaseHeight} 是纯噪声解析计算，随时可查。
 * <p>
 * 为什么搜索半径封顶 48：结构引用的登记窗口只有起点区块 ±8
 * （{@code ChunkGenerator#createReferences} 只扫 [c-8, c+8]），村庄件水平延展
 * ≤ max_distance_from_center(80) + 搜索偏移(48) 后恰好仍在窗口内，离远了边缘建筑
 * 会因缺引用不生成（半个村子）。
 */
public class CloudVillageStructure extends Structure {

    /**
     * 足迹预检半径默认值（格）。
     * <p>
     * 早期用 60（"典型村庄 union 半径"），但结构允许延展到
     * {@code max_distance_from_center}（默认 80）⇒ 会有实际足迹超出预检范围、
     * 选完才发现边缘贴不住的情况。现在默认与 80 对齐，并开放成 JSON 可调
     * （调小可以放宽落村率、调大更保守）。
     */
    private static final int FOOTPRINT_RADIUS = 60;
    /** 足迹采样密度：每轴最多约 41 个采样点。 */
    private static final int MAX_SAMPLES_PER_AXIS = 40;
    /** 默认：足迹内采到云柱的占比下限（云面够不够大）。 */
    private static final double MIN_COVERAGE = 0.60;
    /**
     * 默认：足迹内地表最高-最低的上限（太陡时街道贴地会把村子拉得散架）。
     * <p>
     * 云层的落差本来就没有主世界陡，24 太宽松；但实测降到 12 会把落村率压到 ~1.1%
     * （离线下限：60m/0.70 覆盖率/12 → 每格 1.1%，平均村间距 3.6km，玩家"最近 5000 格外"）。
     * 取 **20**：落村率回到 5.2%（约 1.7km 一个，与原 24 基本持平），仍然挡掉大片陡坡。
     * 街道爬高已由 `getBaseHeight` 的 3×3 中值平滑 + 排除薄云片解决，不再依赖这个门槛。
     */
    private static final int MAX_ROUGHNESS = 20;
    /** 锚点（起点件地面）上限：+ 街道/建筑高度要留在世界内（世界顶 y=319）。 */
    private static final int MAX_ANCHOR_Y = 292;

    /** 锚点搜索步长（格）。 */
    private static final int SEARCH_STEP = 16;
    /** 锚点搜索半径默认值（格）。受结构引用窗口限制，封顶 48。 */
    private static final int SEARCH_RADIUS = 48;
    /** 候选锚点之间的最小间隔（格）：太近的候选足迹几乎一样，白试。 */
    private static final int CANDIDATE_SEPARATION = 24;
    /** 最多尝试几个候选锚点。 */
    private static final int MAX_CANDIDATES = 8;

    /**
     * 锚点模式：{@code false} = 旧行为（从区块中心向外搜最近云柱顶，起点可横向漂移最多 search_radius 格）；
     * {@code true} = 方案 A（起点**固定在区块中心列**，只用噪声挑高度；该列没云就直接不生成）。
     * <p>
     * 为什么要有 centered 模式：`/locate structure` 返回的是
     * {@code StructurePlacement.getLocatePos(结构起始区块)} = 区块最小角 + {@code locate_offset}（静态常量），
     * 它与 {@code findGenerationPoint} 里把起点横向挪到哪里**毫无关系**。向外搜的旧办法必然让"指令坐标"
     * 与"实体位置"差出 search_radius（祭坛/塔 32 格、村庄 48 格）。
     * 天境的地牢（`BronzeDungeonStructure` / Aether II 的 `SentryRuinsStructure`）也是**只按区块中点列**取 X/Z，
     * 只在 Y 上做噪声/柱扫描，所以它们的 locate 误差 ≤ 半个区块。
     * <p>
     * 村庄不启用该模式：村庄体量大、还会靠拼图向外延伸，几十格的起点偏差不影响"找到村庄"。
     */
    private static final boolean CENTERED = false;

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
            Codec.intRange(2, 24).optionalFieldOf("max_roughness", MAX_ROUGHNESS)
                    .forGetter(s -> s.maxRoughness),
            // 足迹预检半径：默认 80（与 max_distance_from_center 对齐）
            Codec.intRange(16, 128).optionalFieldOf("footprint_radius", FOOTPRINT_RADIUS)
                    .forGetter(s -> s.footprintRadius),
            // 锚点模式：false(默认) = 向外搜最近云柱（村庄用）；true = 固定在区块中心列（祭坛/塔用）
            Codec.BOOL.optionalFieldOf("anchor_centered", CENTERED)
                    .forGetter(s -> s.anchorCentered)
    ).apply(instance, CloudVillageStructure::new));

    private final ResourceKey<StructureTemplatePool> startPool;
    private final int size;
    private final net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance maxDistanceFromCenter;
    private final int searchRadius;
    private final double minCoverage;
    private final int maxRoughness;
    private final int footprintRadius;
    private final boolean anchorCentered;

    public CloudVillageStructure(StructureSettings settings, ResourceKey<StructureTemplatePool> startPool,
                                 int size, net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.MaxDistance maxDistanceFromCenter,
                                 int searchRadius, double minCoverage, int maxRoughness, int footprintRadius,
                                 boolean anchorCentered) {
        super(settings);
        this.startPool = startPool;
        this.size = size;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
        this.searchRadius = searchRadius;
        this.minCoverage = minCoverage;
        this.maxRoughness = maxRoughness;
        this.footprintRadius = footprintRadius;
        this.anchorCentered = anchorCentered;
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

        // ---- 非云维度：直接用目标维度的地表高度（否则 /place structure 会按云层噪声放到 y≈280）----
        // 我们自己的选区逻辑（云柱顶 / 覆盖率 / 落差）只对云维度有意义；其它维度（超平坦、主世界）
        // 一律退回 `getBaseHeight`，这样 `/place structure` 与未来的跨维度复用都能落在实际地面上。
        if (!(context.chunkGenerator() instanceof CloudChunkGenerator)) {
            int surfaceY = context.chunkGenerator().getBaseHeight(
                    cx, cz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            return JigsawPlacement.addPieces(
                    context,
                    pool,
                    Optional.empty(),
                    this.size,
                    new BlockPos(cx, surfaceY, cz),
                    true,
                    Optional.empty(),
                    this.maxDistanceFromCenter,
                    PoolAliasLookup.EMPTY,
                    DimensionPadding.ZERO,
                    LiquidSettings.APPLY_WATERLOGGING);
        }

        // ---- 方案 A：锚点固定在区块中心列，只在 Y 上找云柱顶 ----
        // 这样结构起始区块就是"有云的那一列所在区块"，/locate 的位置与实际建筑重合（误差 ≤ 半个区块）。
        if (this.anchorCentered) {
            int top = CloudChunkGenerator.columnTopY(cx, cz);
            if (top == CloudChunkGenerator.NO_SURFACE || top > MAX_ANCHOR_Y) {
                return Optional.empty();
            }
            if (!candidatePasses(cx, cz)) {
                return Optional.empty();
            }
            return JigsawPlacement.addPieces(
                    context, pool, Optional.empty(), this.size,
                    new BlockPos(cx, top + 1, cz),
                    true, Optional.empty(), this.maxDistanceFromCenter,
                    PoolAliasLookup.EMPTY, DimensionPadding.ZERO, LiquidSettings.APPLY_WATERLOGGING);
        }

        // ---- 找锚点：从选中区块向外最近的云柱顶（生物群系合格）----
        List<int[]> candidates = findCandidates(context, cx, cz);
        for (int[] candidate : candidates) {
            int ax = candidate[0];
            int az = candidate[1];
            int top = candidate[2];
            if (top > MAX_ANCHOR_Y) {
                continue;
            }
            if (!candidatePasses(ax, az)) {
                continue;
            }

            // ---- 落位全部交给原版 jigsaw：起点钉在云面上，街道 terrain_matching 自己贴地 ----
            return JigsawPlacement.addPieces(
                    context,
                    pool,
                    Optional.empty(),
                    this.size,
                    new BlockPos(ax, top + 1, az),
                    true,
                    Optional.empty(),
                    this.maxDistanceFromCenter,
                    PoolAliasLookup.EMPTY,
                    DimensionPadding.ZERO,
                    LiquidSettings.APPLY_WATERLOGGING);
        }
        return Optional.empty();
    }

    /**
     * 候选点名义足迹预检：以候选点为中心、半径 {@link #FOOTPRINT_RADIUS} 的方形区域内，
     * 云柱覆盖率 ≥ {@code min_coverage}、地表高差 ≤ {@code max_roughness} 才放行。
     * <p>
     * 这是"点名预检"：真实村庄形状要装配之后才知道，但装配有成本（模板解析 + 随机数），
     * 名义半径 60 覆盖典型村庄 union 的量级即可；真正的贴合交给 terrain_matching。
     */
    private boolean candidatePasses(int ax, int az) {
        int span = this.footprintRadius;
        int step = Math.max(3, (span * 2 + MAX_SAMPLES_PER_AXIS - 1) / MAX_SAMPLES_PER_AXIS);
        List<Integer> tops = new ArrayList<>();
        int total = 0;
        for (int sx = ax - span; sx <= ax + span; sx += step) {
            for (int sz = az - span; sz <= az + span; sz += step) {
                total++;
                int top = CloudChunkGenerator.columnTopY(sx, sz);
                if (top != CloudChunkGenerator.NO_SURFACE) {
                    tops.add(top);
                }
            }
        }
        if (tops.isEmpty() || (double) tops.size() / total < this.minCoverage) {
            return false;
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int t : tops) {
            min = Math.min(min, t);
            max = Math.max(max, t);
        }
        return max - min <= this.maxRoughness;
    }

    /**
     * 从区块中心向外一圈圈找最近的云柱顶作为候选锚点。
     * <p>
     * 同时把生物群系不合格的列直接滤掉（雷暴群系故意不进 has_structure/cloud_village
     * 标签）——{@code findValidGenerationPoint} 最后还会按起点位置复核一次群系，
     * 这里先滤免得白跑预检。返回的候选按发现顺序（大致按距离）排列。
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
