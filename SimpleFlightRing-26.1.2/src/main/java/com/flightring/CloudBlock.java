package com.flightring;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 云块 (cloud block): the soft outer skin of every cloud body in {@code simpleflightring:the_cloud}.
 * <p>
 * Modelled on vanilla cobweb: no collision, so an entity that steps on it slowly sinks into the block
 * ({@code makeStuckInBlock} drops the movement speed to 40% horizontally and 8% vertically) and finally
 * falls through. Because {@code makeStuckInBlock} also resets the fall distance, sinking into a cloud
 * never hurts - the player lands softly on the solid thick cloud core underneath.
 * <p>
 * <b>The flight ring exception</b> (user 2026-11-19): while the player carries <i>any</i> flight ring
 * that still has flight time left, the block is as solid as any normal block and can be walked on
 * without costing durability - the exact counterpart of vanilla's "leather boots on powder snow".
 * That is implemented the same way powder snow does it: {@link #getCollisionShape} only returns the
 * full box for an entity that may walk on it, and only when it is standing on top.
 */
public class CloudBlock extends Block {

    public static final MapCodec<CloudBlock> CODEC = simpleCodec(CloudBlock::new);

    /** 云维度：在这个维度里，除了玩家以外的生物可以直接站上云块。 */
    private static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> THE_CLOUD =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    Identifier.fromNamespaceAndPath(FlightRingMod.MODID, "the_cloud"));

    /** Sink speed while inside: 50% horizontal, 30% vertical (cobweb is 25% / 5%; clouds sink faster). */
    /**
     * 这个实体在当前维度/状态下能不能站在云上：玩家看戒指，其它生物在云维度里直接可以。
     * 云块的变体（半砖/楼梯/墙）共用这套判定，保证"穿透"特性一致。
     */
    public static boolean mayStandOnCloud(BlockGetter level, Entity entity) {
        return entity instanceof Player player ? FlightHandler.hasUsableRing(player) : isCloudDimension(level);
    }

    private static final Vec3 SINK_SPEED = new Vec3(0.5D, 0.3D, 0.5D);

    public CloudBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    /**
     * Solid only for a player who carries a usable flight ring, and only while that player stands on
     * top of the block (the powder-snow rule: no climbing the sides, no pushing into the block).
     */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                           CollisionContext context) {
        if (context instanceof EntityCollisionContext entityContext) {
            Entity entity = entityContext.getEntity();
            boolean mayStand = entity instanceof Player player
                    ? FlightHandler.hasUsableRing(player)
                    // 非玩家生物：在云维度里一律可以站上去，免得它们陷进云里卡住
                    : isCloudDimension(level);
            if (mayStand && context.isAbove(Shapes.block(), pos, false) && !context.isDescending()) {
                return super.getCollisionShape(state, level, pos, context);
            }
        }
        return Shapes.empty();
    }

    /**
     * Culls the faces between two neighbouring cloud blocks. Without this the inner faces of a cloud body are
     * still drawn, and because the block is translucent they pile up into a visible "sheet in the middle" -
     * the same reason vanilla glass skips rendering between two glass blocks.
     */
    @Override
    protected boolean skipRendering(BlockState state, BlockState neighbour, Direction direction) {
        // 只有"邻居也是完整云块"才整面剔除。
        // 对半砖/楼梯/墙**不能**剔除：它们只占了一部分面，整面剔除会把露出来的那部分也挖掉（露洞）。
        // 那种情况下由变体自己剔除它的边界面（见 CloudSlabBlock/CloudStairBlock/CloudWallBlock），
        // 我们这边照画完整的那个面，刚好把边界盖住。
        return isFullCloudCube(neighbour) || super.skipRendering(state, neighbour, direction);
    }

    /** 邻居是不是"完整的云块本体"（不是半砖/楼梯/墙这类只占一部分面的变体）。 */
    public static boolean isFullCloudCube(BlockState state) {
        return state.getBlock() == ModBlocks.CLOUD_BLOCK.get();
    }

    /**
     * 邻居是不是"云材质"（云块本体 + 它的半砖/楼梯/墙）。
     * <p>
     * 半透明方块相邻时，两边都会画各自的那个面，叠起来就是一张能看见的"纸片"。
     * 原版玻璃的解法是 {@code skipRendering}：邻居也是玻璃就不画。云块本体早就有这个判定，
     * 但**变体类（楼梯/半砖/墙）一直没有实现**，所以"变体 ↔ 云块""变体 ↔ 变体"之间的内面
     * 照样重复绘制（用户 2026-11-29：楼梯看过去中间有一片、拐角发白）。
     */
    public static boolean isCloudMaterial(BlockState state) {
        return state.getBlock() == ModBlocks.CLOUD_BLOCK.get()
                || state.getBlock() == ModBlocks.CLOUD_BLOCK_SLAB.get()
                || state.getBlock() == ModBlocks.CLOUD_BLOCK_STAIRS.get()
                || state.getBlock() == ModBlocks.CLOUD_BLOCK_WALL.get();
    }

    static boolean isCloudDimension(BlockGetter level) {
        return level instanceof net.minecraft.world.level.Level world && world.dimension().equals(THE_CLOUD);
    }

    /** Everyone else slowly sinks through, exactly like cobweb (which also resets the fall distance). */
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                                InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        if (entity instanceof Player player ? FlightHandler.hasUsableRing(player) : isCloudDimension(level)) {
            return;
        }
        entity.makeStuckInBlock(state, SINK_SPEED);
    }
}
