package com.flightring;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * 云上村庄的<b>地基件</b>：让 jigsaw 村庄"坐实"在云面上。
 * <p>
 * 村庄按足迹中位数地表锚定后，个别柱位还是会有偏差：
 * <ul>
 *   <li><b>凹坑 / 洞口 / 岛缘</b> → 部分楼层悬空 —— <b>填</b>：把锚点下
 *       {@link #FILL_DEPTH} 格内的空气补成<b>厚云块</b>，浮空楼层下面自然长出云台；</li>
 *   <li><b>鼓包</b> → 建筑嵌进地里 —— <b>削</b>：把锚点上 {@link #CARVE_HEIGHT} 格内
 *       生成器放出来的云方块（云块/厚云块）清成空气，削出一个平整地基面。
 *       只削生成器自己的方块，不削任何结构方块。</li>
 * </ul>
 * 没有云的列（岛屿边缘以外）两个方向都跳过，避免往虚空里"生长"出台子。
 * <p>
 * 本件必须排在 jigsaw 件<b>之前</b>放置（pieces 按列表顺序 postProcess）：
 * 反过来的话，"削"会把建筑自己铺的地面（映射成厚云块的 grass path 等）一起削掉。
 * 结构配置为 {@code terrain_adaptation: none}，本件不参与 Beardifier 的地形适配。
 */
public class CloudFoundationPiece extends StructurePiece {

    /** 锚点向下补多深：悬空楼层下面填出来的"云台"最大厚度（与选址门槛 max_roughness=24 配套）。 */
    public static final int FILL_DEPTH = 24;
    /** 锚点向上最多削多高：把高出地基面的鼓包削平（与选址门槛 max_roughness=24 配套）。 */
    public static final int CARVE_HEIGHT = 24;

    /** 村庄地基面（建筑的地板层 = anchorY + 1）。 */
    private final int anchorY;

    public CloudFoundationPiece(int minX, int minZ, int maxX, int maxZ, int anchorY) {
        super(ModWorldGen.CLOUD_FOUNDATION_PIECE.get(), 0,
                new BoundingBox(minX,
                                Math.max(anchorY + 1 - FILL_DEPTH, CloudChunkGenerator.WORLD_MIN_Y),
                                minZ,
                                maxX,
                                Math.min(anchorY + CARVE_HEIGHT,
                                         CloudChunkGenerator.WORLD_MIN_Y + CloudChunkGenerator.WORLD_GEN_DEPTH - 1),
                                maxZ));
        this.anchorY = anchorY;
        this.setOrientation(null);
    }

    public CloudFoundationPiece(CompoundTag tag) {
        super(ModWorldGen.CLOUD_FOUNDATION_PIECE.get(), tag);
        this.anchorY = tag.getIntOr("AnchorY", 0);
        this.setOrientation(null);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("AnchorY", this.anchorY);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos referencePos) {
        BoundingBox box = this.getBoundingBox();
        int x0 = Math.max(box.minX(), chunkBox.minX());
        int x1 = Math.min(box.maxX(), chunkBox.maxX());
        int z0 = Math.max(box.minZ(), chunkBox.minZ());
        int z1 = Math.min(box.maxZ(), chunkBox.maxZ());
        if (x1 < x0 || z1 < z0) {
            return;                        // 本区块不在足迹内
        }

        BlockState thick = ModBlocks.THICK_CLOUD_BLOCK.get().defaultBlockState();
        BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                // 没有云的列不填不削：避免在岛屿边缘往虚空里"生长"出台子
                if (CloudChunkGenerator.columnTopY(x, z) == CloudChunkGenerator.NO_SURFACE) {
                    continue;
                }
                // 削：锚点上方多出来的云削平（只削生成器自己的云方块）
                for (int y = this.anchorY + 1; y <= this.anchorY + CARVE_HEIGHT; y++) {
                    cursor.set(x, y, z);
                    if (isCloud(level.getBlockState(cursor))) {
                        level.setBlock(cursor, air, 2);
                    }
                }
                // 填：锚点（含）向下 16 格内的空腔补厚云块，把悬空房间的"柱脚"接上地面
                for (int y = this.anchorY; y >= this.anchorY + 1 - FILL_DEPTH; y--) {
                    cursor.set(x, y, z);
                    if (level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, thick, 2);
                    }
                }
            }
        }
    }

    private static boolean isCloud(BlockState state) {
        return state.is(ModBlocks.CLOUD_BLOCK.get()) || state.is(ModBlocks.THICK_CLOUD_BLOCK.get());
    }
}
