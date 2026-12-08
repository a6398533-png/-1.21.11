package com.example.electricity;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/** Любой блок, подключаемый к электросети. */
public interface ElectricBlock {
    /** Проводит ли блок ток в этом состоянии (выключенный рубильник — нет). */
    default boolean conducts(BlockState state) {
        return true;
    }

    /** Активные блоки сами тикают и «ведут» расчёт сети. */
    default boolean active() {
        return false;
    }

    default boolean isBattery() {
        return false;
    }

    /** Вырабатываемая мощность, Вт. */
    default int production(BlockState state, ServerWorld world, BlockPos pos) {
        return 0;
    }

    /** Потребляемая мощность, Вт. */
    default int demand(BlockState state) {
        return 0;
    }

    /** Применить результат расчёта: есть питание или нет. */
    default BlockState withPowered(BlockState state, boolean powered) {
        return state;
    }

    static boolean holdsMultimeter(PlayerEntity player) {
        return player.getStackInHand(Hand.MAIN_HAND).getItem() instanceof MultimeterItem;
    }
}
