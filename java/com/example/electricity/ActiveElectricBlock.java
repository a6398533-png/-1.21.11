package com.example.electricity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/** Электрический блок, который сам тикает (генераторы, потребители, аккумуляторы). */
public abstract class ActiveElectricBlock extends Block implements ElectricBlock {
    protected ActiveElectricBlock(Settings settings) {
        super(settings);
    }

    @Override
    public boolean active() {
        return true;
    }

    /** Как часто блок обновляется, в тиках. */
    protected int tickInterval() {
        return 20;
    }

    /** Собственная логика блока перед расчётом сети (горение топлива, шок и т. п.). */
    protected void step(BlockState state, ServerWorld world, BlockPos pos) {}

    /** Правый клик (если в руке не мультиметр). */
    protected ActionResult use(BlockState state, World world, BlockPos pos, PlayerEntity player) {
        return ActionResult.PASS;
    }

    @Override
    protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        world.scheduleBlockTick(pos, this, 1);
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        BlockState current = world.getBlockState(pos);
        if (!current.isOf(this)) return;
        step(current, world, pos);
        ElectricNetwork.update(world, pos, tickInterval());
        if (world.getBlockState(pos).isOf(this)) {
            world.scheduleBlockTick(pos, this, tickInterval());
        }
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (ElectricBlock.holdsMultimeter(player)) return ActionResult.PASS;
        return use(state, world, pos, player);
    }
}
