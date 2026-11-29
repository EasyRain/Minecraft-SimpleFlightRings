package com.flightring;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * 云层之上的地形生成器（M2）。
 * <p>
 * 密度模型照《天境》：**三维噪声 × 一条竖直渐变**（band）—— 云岛被限制在一条高度带里、
 * 中间厚两端薄，每片云的带中心高低不同（{@link #ALT_RANGE}）。
 * <p>
 * 生成分成明确的三步（用户 2026-11-20 提出的做法，比"逐格判断材质"可靠得多）：
 * <ol>
 *   <li><b>先建实心体</b>：整片云岛先用 <b>厚云块</b> 填满（密度 &gt; 阈值，且不在洞穴里）；</li>
 *   <li><b>再铺云皮</b>：只在**侧面和底面**暴露的一圈（外两格）换成云块，顶面保持厚云块；</li>
 *   <li><b>最后挖洞</b>：洞穴在第一步就已经排除，所以洞是真的空腔，洞壁自然落在"暴露的一圈"里，
 *       自动变成云皮。</li>
 * </ol>
 * 这样"云皮"永远是贴着空气的那层，不会出现厚云块从侧壁戳出来的情况 ——
 * 之前用"邻居列高度区间"近似判断暴露面，洞穴一挖空就判错。
 */
public class CloudChunkGenerator extends ChunkGenerator {

    public static final MapCodec<CloudChunkGenerator> CODEC =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)
            ).apply(instance, CloudChunkGenerator::new));

    /** 云柱顶基准：云海主层基准高度（y）。 */
    public static final int BASE_Y = 256;
    /** 这一列没有任何云方块（给云上村庄选址用）。 */
    public static final int NO_SURFACE = Integer.MIN_VALUE;
    /** 世界最小 y（与 {@link #getMinY()} 一致，静态方法里用）。 */
    public static final int WORLD_MIN_Y = -64;
    /** 世界生成高度（与 {@link #getGenDepth()} 一致，静态方法里用）。 */
    public static final int WORLD_GEN_DEPTH = 384;
    /** 每片云的高度带中心在这个范围内起伏（±）。 */
    public static final int ALT_RANGE = 52;
    /** 竖向半高。 */
    public static final double BAND_HALF = 24.0;
    /** 云皮厚度（格）：距离空气这么多格以内都算"壳"。 */
    public static final int SHELL = 2;

    /**
     * 结构"填缝"（terrain adaptation）强度系数。
     * <p>
     * 直接复用原版 {@code Beardifier} 的贡献：每栋 rigid 建筑包围盒下方按高斯核把密度抬起来，
     * 我们把它加到自己的密度上、和 {@link #SOLID_THRESHOLD} 比较，于是悬空部件底下会自动
     * 长出锥形云垫（就是原版村庄那种土垫，只是换成云）。
     */
    private static final double BEARD_WEIGHT = 2.0D;

    /** 允许云垫向上溢出的格数（云垫会高出云带窗口）。 */
    private static final int BEARD_MARGIN = 24;

    /** 村庄包围盒外扩多少格就不生成薄云片（留一点余量给街道/建筑的边缘）。 */
    private static final int VILLAGE_PATCH_PAD = 8;

    private static final double BAND_WEIGHT = 1.25;
    private static final double DETAIL = 0.55;
    private static final double SOLID_THRESHOLD = 0.52;
    private static final double CAVE_THRESHOLD = 0.55;
    /** 顶部两层允许被掏穿的阈值（更高 = 破口更少）。 */
    private static final double CAVE_BREACH_THRESHOLD = 0.66;

    private static final double CONTINENT_SCALE = 620.0;
    private static final double ISLAND_SCALE = 88.0;
    private static final double ALT_SCALE = 700.0;
    private static final double DETAIL_SCALE = 30.0;
    private static final double CAVE_SCALE = 32.0;
    private static final double PATCH_SCALE = 44.0;

    private static final double CONTINENT_LO = 0.22;
    private static final double CONTINENT_HI = 0.46;
    private static final double ISLAND_LO = 0.34;
    private static final double ISLAND_HI = 0.56;
    private static final double PATCH_LO = 0.50;
    private static final double PATCH_HI = 0.70;

    private static final long SEED_CONTINENT = 0x51A7C0DEL;
    private static final long SEED_ISLAND = 0x2B7E1516L;
    private static final long SEED_WARP = 0x6A09E667L;
    private static final long SEED_ALT = 0x1F83D9ABL;
    private static final long SEED_DETAIL = 0x71374491L;
    private static final long SEED_CAVE = 0x428A2F98L;
    private static final long SEED_PATCH = 0xB5C0FBCFL;
    private static final long SEED_PATCH_ALT = 0xE9B5DBA5L;

    /**
     * 调试开关：只生成厚云块（不铺云皮、不挖洞、不放云片）。
     * 用来确认"侧壁戳出来的凸起"到底是密度场本身的形状，还是材质分配的问题。
     */
    public static final boolean DEBUG_THICK_ONLY = false;

    /** 邻域边长：16 区块 + 两侧各 2 格（云皮要往外看两格）。 */
    private static final int NEIGHBOURHOOD = 20;

    public CloudChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    private static double horizontalMask(int x, int z) {
        double wx = x + CloudNoise.fbm(x, z, 260.0, 2, SEED_WARP) * 56.0;
        double wz = z + CloudNoise.fbm(x + 7919, z - 104729, 260.0, 2, SEED_WARP) * 56.0;

        double continent = CloudNoise.smoothstep(CONTINENT_LO, CONTINENT_HI,
                CloudNoise.fbm(wx, wz, CONTINENT_SCALE, 3, SEED_CONTINENT));
        double island = CloudNoise.smoothstep(ISLAND_LO, ISLAND_HI,
                CloudNoise.fbm(wx, wz, ISLAND_SCALE, 2, SEED_ISLAND));
        double islandOnly = island * (1.0 - CloudNoise.smoothstep(0.0, 0.25, continent));
        return Math.max(continent, islandOnly * 0.92);
    }

    private static double bandCenter(int x, int z) {
        return BASE_Y + CloudNoise.fbm(x, z, ALT_SCALE, 3, SEED_ALT) * ALT_RANGE;
    }

    /** 纯密度（不含洞穴）。 */
    private static double densityAt(int x, int y, int z, double mask, double center) {
        double t = (y - center) / BAND_HALF;
        if (t <= -1.0 || t >= 1.0) {
            return Double.NEGATIVE_INFINITY;
        }
        double band = 1.0 - t * t;
        double detail = CloudNoise.value3(x, y * 1.6, z, DETAIL_SCALE, SEED_DETAIL);
        double detailWeight = DETAIL * CloudNoise.smoothstep(0.02, 0.32, mask);
        return mask * band * BAND_WEIGHT + detail * detailWeight;
    }

    private static boolean isCave(int x, int y, int z) {
        return CloudNoise.value3(x, y * 1.33, z, CAVE_SCALE, SEED_CAVE) > CAVE_THRESHOLD;
    }

    /**
     * 顶部两层的洞穴判定：阈值抬高。
     * <p>
     * 之前顶部两层一律不掏，于是**挖到地表的洞穴会被两层实心块盖住**，看起来像给洞口盖了个盖子
     * （用户 2026-11-20）。现在只有洞穴噪声特别强的地方才允许把地表掏穿 ——
     * 大部分地表仍然完整，但偶尔会出现真正的洞口。
     */
    private static boolean isCaveBreach(int x, int y, int z) {
        return CloudNoise.value3(x, y * 1.33, z, CAVE_SCALE, SEED_CAVE) > CAVE_BREACH_THRESHOLD;
    }

    private static double patchStrength(int x, int z) {
        return CloudNoise.smoothstep(PATCH_LO, PATCH_HI, CloudNoise.fbm(x, z, PATCH_SCALE, 2, SEED_PATCH));
    }

    private static int patchTop(int x, int z) {
        return BASE_Y + 55 + (int) Math.round(CloudNoise.fbm(x, z, 160.0, 2, SEED_PATCH_ALT) * 22.0);
    }

    /** 该水平坐标是否落在某个村庄的（外扩 {@link #VILLAGE_PATCH_PAD} 格）包围盒内。 */
    private static boolean insideVillage(int x, int z,
                                         List<net.minecraft.world.level.levelgen.structure.BoundingBox> boxes) {
        for (net.minecraft.world.level.levelgen.structure.BoundingBox box : boxes) {
            if (x >= box.minX() - VILLAGE_PATCH_PAD && x <= box.maxX() + VILLAGE_PATCH_PAD
                    && z >= box.minZ() - VILLAGE_PATCH_PAD && z <= box.maxZ() + VILLAGE_PATCH_PAD) {
                return true;
            }
        }
        return false;
    }

    private BlockState cloud() {
        return ModBlocks.CLOUD_BLOCK.get().defaultBlockState();
    }

    private BlockState thick() {
        return ModBlocks.THICK_CLOUD_BLOCK.get().defaultBlockState();
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState,
                                                        StructureManager structureManager, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        int minY = this.getMinY();
        int maxY = minY + this.getGenDepth();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        int originX = pos.getMinBlockX() - SHELL;
        int originZ = pos.getMinBlockZ() - SHELL;

        // 这次生成的高度窗口：覆盖邻域里所有列的云带（上下各留 2 格给云皮判定）
        double minCenter = Double.MAX_VALUE;
        double maxCenter = -Double.MAX_VALUE;
        for (int ix = 0; ix < NEIGHBOURHOOD; ix++) {
            for (int iz = 0; iz < NEIGHBOURHOOD; iz++) {
                double c = bandCenter(originX + ix, originZ + iz);
                minCenter = Math.min(minCenter, c);
                maxCenter = Math.max(maxCenter, c);
            }
        }
        int wy0 = Math.max(minY, (int) Math.floor(minCenter - BAND_HALF) - SHELL);
        int wy1 = Math.min(maxY - 1, (int) Math.ceil(maxCenter + BAND_HALF) + SHELL + BEARD_MARGIN);
        int height = wy1 - wy0 + 1;

        // 村庄包围盒（水平范围）：这些区域里不再生成高空薄云片。
        // ★ 必须用 StructureManager.startsForStructure（原版 Beardifier 就是这么拿的）：
        // 它会按需把相邻区块推进到 STRUCTURE_REFERENCES，从而"看见"起点在本区块之外的村庄；
        // 而 chunk.getAllStarts() 在 NOISE 阶段只含本区块自己的 start，拿不到邻居的（实测漏避让）。
        final List<net.minecraft.world.level.levelgen.structure.BoundingBox> villageBoxes =
                new java.util.ArrayList<>();
        if (structureManager != null) {
            for (net.minecraft.world.level.levelgen.structure.StructureStart start
                    : structureManager.startsForStructure(pos,
                    structure -> structure.type() == ModWorldGen.CLOUD_VILLAGE_TYPE.get())) {
                if (start.isValid()) {
                    villageBoxes.add(start.getBoundingBox());
                }
            }
        }

        // 结构地形垫（原版 beard）：只有 terrainAdjustment != NONE 的结构、且是 rigid 部件才会计入
        final net.minecraft.world.level.levelgen.Beardifier beard = structureManager == null
                ? null
                : net.minecraft.world.level.levelgen.Beardifier.forStructuresInChunk(structureManager, pos);
        final int[] beardPos = new int[3];
        final net.minecraft.world.level.levelgen.DensityFunction.FunctionContext beardContext =
                new net.minecraft.world.level.levelgen.DensityFunction.FunctionContext() {
                    @Override
                    public int blockX() {
                        return beardPos[0];
                    }

                    @Override
                    public int blockY() {
                        return beardPos[1];
                    }

                    @Override
                    public int blockZ() {
                        return beardPos[2];
                    }
                };

        // ---- 第一步：实心体（厚云块），洞穴直接排除 ----
        boolean[][][] solid = new boolean[NEIGHBOURHOOD][height][NEIGHBOURHOOD];
        int[][] columnTop = new int[NEIGHBOURHOOD][NEIGHBOURHOOD];
        for (int ix = 0; ix < NEIGHBOURHOOD; ix++) {
            for (int iz = 0; iz < NEIGHBOURHOOD; iz++) {
                columnTop[ix][iz] = Integer.MIN_VALUE;
            }
        }
        for (int ix = 0; ix < NEIGHBOURHOOD; ix++) {
            for (int iz = 0; iz < NEIGHBOURHOOD; iz++) {
                int x = originX + ix;
                int z = originZ + iz;
                double mask = horizontalMask(x, z);
                boolean emptyColumn = mask <= 0.02;
                if (emptyColumn && beard == null) {
                    continue;
                }
                double center = bandCenter(x, z);
                for (int iy = 0; iy < height; iy++) {
                    int y = wy0 + iy;
                    double density = emptyColumn ? Double.NEGATIVE_INFINITY
                            : densityAt(x, y, z, mask, center);
                    if (beard != null) {
                        beardPos[0] = x;
                        beardPos[1] = y;
                        beardPos[2] = z;
                        double beardValue = beard.compute(beardContext) * BEARD_WEIGHT;
                        density = density == Double.NEGATIVE_INFINITY ? beardValue : density + beardValue;
                    }
                    if (density <= SOLID_THRESHOLD) {
                        continue;
                    }
                    solid[ix][iy][iz] = true;
                    columnTop[ix][iz] = Math.max(columnTop[ix][iz], y);
                }
            }
        }
        // 挖洞：顶部两层不掏，保证地表完整（调试模式下整段跳过）
        for (int ix = 0; !DEBUG_THICK_ONLY && ix < NEIGHBOURHOOD; ix++) {
            for (int iz = 0; iz < NEIGHBOURHOOD; iz++) {
                int top = columnTop[ix][iz];
                if (top == Integer.MIN_VALUE) {
                    continue;
                }
                int x = originX + ix;
                int z = originZ + iz;
                for (int iy = 0; iy < height; iy++) {
                    int y = wy0 + iy;
                    if (!solid[ix][iy][iz]) {
                        continue;
                    }
                    boolean cave = y < top - 1 ? isCave(x, y, z) : isCaveBreach(x, y, z);
                    if (cave) {
                        solid[ix][iy][iz] = false;
                    }
                }
            }
        }

        // ---- 第二步：铺云皮（侧面、底面外 SHELL 格），第三步顺手把方块写进区块 ----
        BlockState cloudState = cloud();
        BlockState thickState = thick();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int ix = dx + SHELL;
                int iz = dz + SHELL;
                int x = pos.getMinBlockX() + dx;
                int z = pos.getMinBlockZ() + dz;

                for (int iy = 0; iy < height; iy++) {
                    if (!solid[ix][iy][iz]) {
                        continue;
                    }
                    int y = wy0 + iy;
                    // 只按"有没有贴着空气"决定材质：侧面/底面暴露的一圈（含侧壁最顶那一格）都铺云皮。
                    // 之前把"该列顶面"一律豁免成厚云块，导致每个侧壁最上面必有一块厚云块，
                    // 云皮只能从它下面开始 —— 就是"云皮像嵌进厚云块里"的观感（用户 2026-11-20）。
                    boolean shell = !DEBUG_THICK_ONLY && exposed(solid, ix, iy, iz, height);
                    cursor.set(x, y, z);
                    chunk.setBlockState(cursor, shell ? cloudState : thickState, false);
                }

                // 高空薄云片
                double strength = DEBUG_THICK_ONLY ? 0.0 : patchStrength(x, z);
                // 村庄包围盒内不生成薄云片：否则街道（terrain_matching）会爬到浮空薄片上，
                // 出现"村庄建到上面一层云"的观感（用户 2026-11-29）。
                if (strength > 0.12 && !insideVillage(x, z, villageBoxes)) {
                    int patchTopY = patchTop(x, z);
                    int top = columnTop[ix][iz];
                    if (top == Integer.MIN_VALUE || Math.abs(patchTopY - top) >= 8) {
                        int thickness = Math.max(1, (int) Math.round(strength * 3.0));
                        for (int i = 0; i < thickness; i++) {
                            int y = patchTopY - i;
                            if (y < minY || y >= maxY) {
                                continue;
                            }
                            cursor.set(x, y, z);
                            chunk.setBlockState(cursor, cloudState, false);
                        }
                    }
                }
            }
        }
        // ★ 显式重算全部高度图。
        // 只靠 setBlockState 的增量更新不够：worldgen 阶段只 prime 了 *WG 变体，
        // 而客户端/地图 mod 用的是 WORLD_SURFACE / OCEAN_FLOOR / MOTION_BLOCKING(_NO_LEAVES)。
        // 实测（用户 2026-11-22）：OCEAN_FLOOR / MOTION_BLOCKING_NO_LEAVES 整列都停在 minY，
        // 于是 Xaero / FTB Chunks 认为"地面在岛底"，传送落进岛内部。
        Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(
                Heightmap.Types.WORLD_SURFACE,
                Heightmap.Types.OCEAN_FLOOR,
                Heightmap.Types.MOTION_BLOCKING,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Heightmap.Types.WORLD_SURFACE_WG,
                Heightmap.Types.OCEAN_FLOOR_WG));
        return CompletableFuture.completedFuture(chunk);
    }

    /**
     * 这一格在 SHELL 格以内是否贴着**侧面或底面**的空气。
     * <p>
     * 只看侧面和底面，不看头顶：头顶贴着空气的格子是"可站立的地表"，要保持厚云块；
     * 但如果它侧面也露着（岛的边缘），那它照样算壳、铺云皮 —— 否则每个侧壁最上面那一格
     * 永远是厚云块，看起来像云皮从它下面才开始。
     */
    /**
     * 某一列云柱**顶部**的 Y（没有云返回 {@link #NO_SURFACE}）。
     * <p>
     * 给云上村庄选址用：jigsaw 结构在 STRUCTURE_STARTS 阶段读高度图是拿不到地形的
     * （区块还没生成），所以只能直接按生成器的噪声算，才能保证村庄坐在云面上、
     * 而不是掉进虚空。扫描上限裁剪到世界顶（带中心最高可到 BASE_Y+ALT_RANGE+BAND_HALF=332，
     * 超过 319 的部分世界里放不下方块）。
     */
    public static int columnTopY(int x, int z) {
        double mask = horizontalMask(x, z);
        if (mask <= 0.02D) {
            return NO_SURFACE;
        }
        double center = bandCenter(x, z);
        int top = Math.min((int) Math.floor(center + BAND_HALF), WORLD_MIN_Y + WORLD_GEN_DEPTH - 1);
        int bottom = (int) Math.floor(center - BAND_HALF);
        for (int y = top; y >= bottom; y--) {
            if (densityAt(x, y, z, mask, center) > SOLID_THRESHOLD) {
                return y;
            }
        }
        return NO_SURFACE;
    }

    private static boolean exposed(boolean[][][] solid, int ix, int iy, int iz, int height) {
        // 侧面只往外看 1 格：看 2 格会让平地的顶面在靠近悬崖处也变成云皮，
        // 表现为"每一层顶面都往侧面延伸两格云块"（用户 2026-11-20）。
        if (isAir(solid, ix - 1, iy, iz, height) || isAir(solid, ix + 1, iy, iz, height)
                || isAir(solid, ix, iy, iz - 1, height) || isAir(solid, ix, iy, iz + 1, height)) {
            return true;
        }
        // 底面保留 SHELL 层（云岛底部本来就该厚一点）
        for (int d = 1; d <= SHELL; d++) {
            if (isAir(solid, ix, iy - d, iz, height)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAir(boolean[][][] solid, int ix, int iy, int iz, int height) {
        if (iy < 0 || iy >= height) {
            return true;
        }
        if (ix < 0 || ix >= NEIGHBOURHOOD || iz < 0 || iz >= NEIGHBOURHOOD) {
            return true;   // 邻域之外当作空气（保守：宁可多做云皮）
        }
        return !solid[ix][iy][iz];
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structureManager, RandomState randomState,
                             ChunkAccess chunk) {
        // 云没有"表面层"：所有方块都在 fillFromNoise 里放好了
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState, BiomeManager biomeManager,
                             StructureManager structureManager, ChunkAccess chunk,
                             net.minecraft.world.level.levelgen.GenerationStep.Carving step) {
        // 云不需要洞穴（洞由三维噪声直接掏出来）
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        // 云维度暂时不刷怪（M3 再说）
    }

    @Override
    public int getGenDepth() {
        return WORLD_GEN_DEPTH;
    }

    @Override
    public int getSeaLevel() {
        return 0;
    }

    @Override
    public int getMinY() {
        return WORLD_MIN_Y;
    }

    /**
     * 某一列"第一个空位"的 Y（原版 {@code getBaseHeight} 语义：返回地表之上第一个可放置的 y）。
     * <p>
     * 本维度只有一层不透明地形（云带）+ 其上的云团，没有液体、也没有高出地形的树叶，
     * 所以三种高度图**基本重合**；但为了不误导调用方，仍按类型区分：
     * <ul>
     *   <li>{@code WORLD_SURFACE*} / {@code MOTION_BLOCKING*}：算上云团顶（{@link #patchTop}），
     *       因为玩家/生物确实能站在云团上；</li>
     *   <li>{@code OCEAN_FLOOR*}：**只算云带本体**（不含云团），语义是"水底"——
     *       本维度没有水，取"可站立地形的最低层"最接近原版含义。</li>
     * </ul>
     * 完全没有云的列返回 {@code minY + 1}（世界内的最小值），而不是 {@code minY - 1}：
     * 后者在世界外，任何拿它当坐标的调用方都会拿到非法高度（原版语义里高度永远 ≥ minY）。
     */
    /**
     * 单列地表高度（云带本体，或"够厚"的云团顶）。{@code getBaseHeight} 与平滑都用它。
     */
    private static int rawSurfaceTop(int x, int z, int minY, int maxY, Heightmap.Types type) {
        double mask = horizontalMask(x, z);
        int top = Integer.MIN_VALUE;
        if (mask > 0.02) {
            double center = bandCenter(x, z);
            for (int y = Math.min(maxY - 1, (int) Math.ceil(center + BAND_HALF)); y >= minY; y--) {
                if (densityAt(x, y, z, mask, center) > SOLID_THRESHOLD) {
                    top = y;
                    break;
                }
            }
        }
        boolean includePatches = type != Heightmap.Types.OCEAN_FLOOR && type != Heightmap.Types.OCEAN_FLOOR_WG;
        if (includePatches) {
            double strength = patchStrength(x, z);
            int patchThickness = Math.max(1, (int) Math.round(strength * 3.0D));
            if (strength > 0.12 && patchThickness >= 3) {
                int patchTopY = patchTop(x, z);
                if (top == Integer.MIN_VALUE || Math.abs(patchTopY - top) >= 8) {
                    top = Math.max(top, patchTopY);
                }
            }
        }
        return top;
    }

    /**
     * 3×3 中值：压掉单列尖峰。云层的细节噪声会造出"一格突起的云包"，
     * `terrain_matching` 的街道会把整段路抬到这种单格凸起上（用户 2026-11-29 实测）。
     * 中值只影响突起/凹陷的单列，平地和缓坡不受影响。
     */
    private static int smoothedSurfaceTop(int x, int z, int minY, int maxY, Heightmap.Types type) {
        int[] tops = new int[9];
        int n = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int t = rawSurfaceTop(x + dx, z + dz, minY, maxY, type);
                if (t != Integer.MIN_VALUE) {
                    tops[n++] = t;
                }
            }
        }
        if (n == 0) {
            return Integer.MIN_VALUE;
        }
        java.util.Arrays.sort(tops, 0, n);
        return tops[n / 2];
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState randomState) {
        int minY = this.getMinY();
        int maxY = minY + this.getGenDepth();
        // 结构贴地用的是 *_WG 系列（getFirstFreeHeight），这里做单列尖峰平滑，
        // 免得街道/地基爬到一格突起的云包上；其它高度图（生物生成、地图）保持原样不做平滑。
        boolean smooth = type == Heightmap.Types.WORLD_SURFACE_WG || type == Heightmap.Types.OCEAN_FLOOR_WG;
        int top = smooth
                ? smoothedSurfaceTop(x, z, minY, maxY, type)
                : rawSurfaceTop(x, z, minY, maxY, type);
        return top == Integer.MIN_VALUE ? minY + 1 : top + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        int minY = this.getMinY();
        int maxY = minY + this.getGenDepth();
        BlockState[] states = new BlockState[this.getGenDepth()];
        java.util.Arrays.fill(states, Blocks.AIR.defaultBlockState());

        double mask = horizontalMask(x, z);
        if (mask > 0.02) {
            double center = bandCenter(x, z);
            int top = Integer.MIN_VALUE;
            for (int y = minY; y < maxY; y++) {
                if (densityAt(x, y, z, mask, center) > SOLID_THRESHOLD) {
                    top = y;
                }
            }
            for (int y = minY; y < maxY; y++) {
                if (densityAt(x, y, z, mask, center) <= SOLID_THRESHOLD) {
                    continue;
                }
                if (y < top - 1 && isCave(x, y, z)) {
                    continue;
                }
                states[y - minY] = thick();
            }
        }
        return new NoiseColumn(minY, states);
    }

    @Override
    public void addDebugScreenInfo(List<String> lines, RandomState randomState, BlockPos pos) {
        lines.add("Cloud mask: " + String.format("%.2f", horizontalMask(pos.getX(), pos.getZ())));
        lines.add("Cloud band center: " + String.format("%.0f", bandCenter(pos.getX(), pos.getZ())));
        lines.add("Patch strength: " + String.format("%.2f", patchStrength(pos.getX(), pos.getZ())));
    }

    /*
     * 注意：**不要**在这里 override createState 去传空的结构集合。
     * 之前为了"云维度里不生成结构"写成了
     *   ChunkGeneratorStructureState.createForFlat(randomState, seed, biomeSource, Stream.empty())
     * —— 那等于把本维度的所有结构集清空，`/locate structure` 和物理生成都会找不到任何结构。
     * 现在直接继承 ChunkGenerator 的默认实现（内部是 createForNormal + 真实的结构集），
     * 云之维度里就能正常生成云上村庄了。
     */
}
