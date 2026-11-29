package com.flightring;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 云块的楼梯变体。
 * <p>
 * 形状用原版逻辑（半砖/阶梯/墙的拼装都在父类里），但**碰撞与下陷完全照云块**：
 * 没戴飞行戒指的玩家、或不在云维度的生物，会被当成没有碰撞体积而缓慢下陷 ——
 * 这样云块的"穿透"特性在变体上也保留（用户 2026-11-21）。
 */
public class CloudStairBlock extends StairBlock {

    public CloudStairBlock(net.minecraft.world.level.block.state.BlockState baseState, Properties properties) {
        super(baseState, properties);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entityContext) {
            Entity entity = entityContext.getEntity();
            if (entity != null && CloudBlock.mayStandOnCloud(level, entity)
                    && context.isAbove(Shapes.block(), pos, true) && !context.isDescending()) {
                return super.getCollisionShape(state, level, pos, context);
            }
        }
        return Shapes.empty();
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                                net.minecraft.world.entity.InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        if (CloudBlock.mayStandOnCloud(level, entity)) {
            return;
        }
        entity.makeStuckInBlock(state, net.minecraft.world.phys.Vec3.ZERO);
    }

    /**
     * 半透明云材质的相邻面剔除。
     * <p>
     * 这里**可以**对任意云材质邻居剔除共享面：我们只是变体（局部方块），
     * 邻居是完整云块时它会照画自己那一整面、正好盖住边界；邻居也是变体时两边互盖。
     * 反过来「完整云块对本变体」那一侧**不能**剔除 —— 那会把露在外面的部分挖掉（露洞），
     * 见 {@link CloudBlock#skipRendering}。
     */
    @Override
    protected boolean skipRendering(BlockState state, BlockState neighbour, Direction direction) {
        return CloudBlock.isCloudMaterial(neighbour) || super.skipRendering(state, neighbour, direction);
    }
}
