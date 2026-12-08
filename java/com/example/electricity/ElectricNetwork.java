package com.example.electricity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Электросеть = все соединённые между собой электрические блоки (по 6 сторонам).
 * Расчёт ведёт один «лидер» — активный блок с наименьшими координатами.
 *
 * Баланс: выработка (Вт) - потребление (Вт).
 *  - излишек заряжает аккумуляторы;
 *  - нехватку покрывают аккумуляторы; если их не хватает — потребители отключаются.
 */
public final class ElectricNetwork {
    public static final int MAX_NODES = 512;
    public static final int STEP_JOULES = 300;   // один «шаг» заряда аккумулятора
    public static final int BATTERY_MAX = 20;    // 20 шагов = 6000 Дж

    public record Node(BlockPos pos, BlockState state, ElectricBlock block) {}

    public record Stats(int nodes, int production, int demand, int batteries, int stored, int capacity, boolean powered) {}

    private ElectricNetwork() {}

    public static List<Node> collect(ServerWorld world, BlockPos start) {
        List<Node> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start.asLong());
        while (!queue.isEmpty() && result.size() < MAX_NODES) {
            BlockPos p = queue.poll();
            BlockState st = world.getBlockState(p);
            if (!(st.getBlock() instanceof ElectricBlock eb) || !eb.conducts(st)) {
                continue;
            }
            result.add(new Node(p, st, eb));
            for (Direction d : Direction.values()) {
                BlockPos n = p.offset(d);
                if (!seen.add(n.asLong())) continue;
                if (!world.getChunkManager().isChunkLoaded(n.getX() >> 4, n.getZ() >> 4)) continue;
                queue.add(n);
            }
        }
        return result;
    }

    private static Stats compute(ServerWorld world, List<Node> nodes) {
        int production = 0, demand = 0, batteries = 0, stored = 0, capacity = 0;
        for (Node n : nodes) {
            ElectricBlock b = n.block();
            production += b.production(n.state(), world, n.pos());
            demand += b.demand(n.state());
            if (b.isBattery()) {
                batteries++;
                stored += n.state().get(ElectricBlocks.BatteryBlock.CHARGE) * STEP_JOULES;
                capacity += BATTERY_MAX * STEP_JOULES;
            }
        }
        int surplus = production - demand;
        boolean powered = surplus >= 0 || stored >= -surplus;
        return new Stats(nodes.size(), production, demand, batteries, stored, capacity, powered);
    }

    /** Данные сети без изменений в мире (для мультиметра). */
    public static Stats stats(ServerWorld world, BlockPos start) {
        return compute(world, collect(world, start));
    }

    /** Один шаг расчёта. Выполняется только у лидера сети. */
    public static void update(ServerWorld world, BlockPos origin, int intervalTicks) {
        List<Node> nodes = collect(world, origin);
        if (nodes.isEmpty()) return;

        long leader = Long.MAX_VALUE;
        for (Node n : nodes) {
            if (n.block().active()) leader = Math.min(leader, n.pos().asLong());
        }
        if (leader != origin.asLong()) return;

        Stats st = compute(world, nodes);
        List<Node> batteries = new ArrayList<>();
        for (Node n : nodes) {
            if (n.block().isBattery()) batteries.add(n);
        }

        int surplusW = st.production() - st.demand();
        double seconds = intervalTicks / 20.0;
        boolean powered;
        if (surplusW >= 0) {
            powered = true;
            if (surplusW > 0 && !batteries.isEmpty()) {
                shift(world, batteries, surplusW * seconds, +1);
            }
        } else {
            double need = -surplusW * seconds;
            if (st.stored() >= need) {
                powered = true;
                shift(world, batteries, need, -1);
            } else {
                powered = false;
            }
        }

        for (Node n : nodes) {
            BlockState cur = world.getBlockState(n.pos());
            BlockState next = n.block().withPowered(cur, powered);
            if (next != cur) {
                world.setBlockState(n.pos(), next, Block.NOTIFY_ALL);
            }
        }
    }

    /** Заряд (+1) или разряд (-1) аккумуляторов на заданное число джоулей. */
    private static void shift(ServerWorld world, List<Node> batteries, double joules, int dir) {
        double steps = joules / STEP_JOULES;
        int n = (int) steps;
        if (world.getRandom().nextDouble() < steps - n) n++;
        while (n > 0) {
            boolean moved = false;
            for (Node b : batteries) {
                if (n <= 0) break;
                BlockState s = world.getBlockState(b.pos());
                int c = s.get(ElectricBlocks.BatteryBlock.CHARGE);
                int nc = c + dir;
                if (nc < 0 || nc > BATTERY_MAX) continue;
                world.setBlockState(b.pos(), s.with(ElectricBlocks.BatteryBlock.CHARGE, nc), Block.NOTIFY_LISTENERS);
                n--;
                moved = true;
            }
            if (!moved) break;
        }
    }
}
