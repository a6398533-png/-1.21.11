package com.example.electricity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.tick.ScheduledTickView;

/** Все электрические блоки мода. */
public final class ElectricBlocks {
    private ElectricBlocks() {}

    // ============================================================ ПРОВОД
    public static class WireBlock extends Block implements ElectricBlock {
        private static final VoxelShape CORE = box(6, 6, 6, 10, 10, 10);
        /** Порядок как у Direction.values(): DOWN, UP, NORTH, SOUTH, WEST, EAST */
        private static final VoxelShape[] ARMS = {
                box(6, 0, 6, 10, 6, 10),
                box(6, 10, 6, 10, 16, 10),
                box(6, 6, 0, 10, 10, 6),
                box(6, 6, 10, 10, 10, 16),
                box(0, 6, 6, 6, 10, 10),
                box(10, 6, 6, 16, 10, 10)
        };

        public WireBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState()
                    .with(Properties.NORTH, false).with(Properties.EAST, false)
                    .with(Properties.SOUTH, false).with(Properties.WEST, false)
                    .with(Properties.UP, false).with(Properties.DOWN, false));
        }

        private static VoxelShape box(double x1, double y1, double z1, double x2, double y2, double z2) {
            return VoxelShapes.cuboid(x1 / 16.0, y1 / 16.0, z1 / 16.0, x2 / 16.0, y2 / 16.0, z2 / 16.0);
        }

        static BooleanProperty prop(Direction d) {
            return switch (d) {
                case NORTH -> Properties.NORTH;
                case EAST -> Properties.EAST;
                case SOUTH -> Properties.SOUTH;
                case WEST -> Properties.WEST;
                case UP -> Properties.UP;
                case DOWN -> Properties.DOWN;
            };
        }

        private static boolean connects(BlockState neighbor) {
            return neighbor.getBlock() instanceof ElectricBlock;
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.NORTH, Properties.EAST, Properties.SOUTH,
                    Properties.WEST, Properties.UP, Properties.DOWN);
        }

        @Override
        public BlockState getPlacementState(ItemPlacementContext ctx) {
            World world = ctx.getWorld();
            BlockPos pos = ctx.getBlockPos();
            BlockState s = getDefaultState();
            for (Direction d : Direction.values()) {
                s = s.with(prop(d), connects(world.getBlockState(pos.offset(d))));
            }
            return s;
        }

        @Override
        protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView tickView,
                                                       BlockPos pos, Direction direction, BlockPos neighborPos,
                                                       BlockState neighborState, Random random) {
            return state.with(prop(direction), connects(neighborState));
        }

        @Override
        protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            VoxelShape shape = CORE;
            for (Direction d : Direction.values()) {
                if (state.get(prop(d))) {
                    shape = VoxelShapes.union(shape, ARMS[d.ordinal()]);
                }
            }
            return shape;
        }
    }

    // ============================================================ РУБИЛЬНИК
    public static class SwitchBlock extends Block implements ElectricBlock {
        public static final BooleanProperty ON = BooleanProperty.of("on");

        public SwitchBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(ON, false));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(ON);
        }

        @Override
        public boolean conducts(BlockState state) {
            return state.get(ON);
        }

        @Override
        protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (ElectricBlock.holdsMultimeter(player)) return ActionResult.PASS;
            if (world.isClient()) return ActionResult.SUCCESS;
            boolean on = !state.get(ON);
            world.setBlockState(pos, state.with(ON, on), Block.NOTIFY_ALL);
            world.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.6f, on ? 0.7f : 0.5f);
            player.sendMessage(Text.literal(on ? "§aРубильник включён" : "§cРубильник выключен"), true);
            return ActionResult.SUCCESS;
        }
    }

    // ============================================================ ГЕНЕРАТОРЫ
    /** Генератор на топливе: 120 Вт, пока горит. */
    public static class FuelGeneratorBlock extends ActiveElectricBlock {
        public static final BooleanProperty LIT = Properties.LIT;
        public static final IntProperty FUEL = IntProperty.of("fuel", 0, 31);
        public static final int OUTPUT = 120;

        public FuelGeneratorBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(LIT, false).with(FUEL, 0));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(LIT, FUEL);
        }

        @Override
        public int production(BlockState state, ServerWorld world, BlockPos pos) {
            return state.get(LIT) ? OUTPUT : 0;
        }

        @Override
        protected void step(BlockState state, ServerWorld world, BlockPos pos) {
            if (!state.get(LIT)) return;
            // 1 единица топлива горит в среднем 20 секунд (шаг — 1 секунда, шанс 1/20)
            if (world.getRandom().nextInt(20) == 0) {
                int fuel = Math.max(0, state.get(FUEL) - 1);
                world.setBlockState(pos, state.with(FUEL, fuel).with(LIT, fuel > 0), Block.NOTIFY_ALL);
            }
            world.spawnParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                    2, 0.15, 0.05, 0.15, 0.01);
        }

        private static int fuelUnits(ItemStack s) {
            if (s.isOf(Items.COAL) || s.isOf(Items.CHARCOAL)) return 4;     // 80 с
            if (s.isOf(Items.COAL_BLOCK)) return 30;
            if (s.isOf(Items.BLAZE_ROD)) return 6;
            if (s.isIn(ItemTags.LOGS)) return 2;
            if (s.isIn(ItemTags.PLANKS)) return 1;
            return 0;
        }

        @Override
        protected ActionResult use(BlockState state, World world, BlockPos pos, PlayerEntity player) {
            if (world.isClient()) return ActionResult.SUCCESS;
            ItemStack held = player.getStackInHand(Hand.MAIN_HAND);
            int add = fuelUnits(held);
            int fuel = state.get(FUEL);
            if (add == 0) {
                player.sendMessage(Text.literal("§6Топливо: §f" + fuel + " / 31 §7(1 ед. ≈ 20 с)"), true);
                return ActionResult.SUCCESS;
            }
            if (fuel + add > 31) {
                player.sendMessage(Text.literal("§cБак полон"), true);
                return ActionResult.SUCCESS;
            }
            if (!player.isCreative()) held.decrement(1);
            world.setBlockState(pos, state.with(FUEL, fuel + add).with(LIT, true), Block.NOTIFY_ALL);
            player.sendMessage(Text.literal("§aЗаправлено. Топливо: " + (fuel + add) + " / 31"), true);
            return ActionResult.SUCCESS;
        }
    }

    /** Ручной генератор: 60 Вт в течение 10 секунд после каждого поворота ручки. */
    public static class HandCrankBlock extends ActiveElectricBlock {
        public static final IntProperty CRANK = IntProperty.of("crank", 0, 10);
        public static final int OUTPUT = 60;

        public HandCrankBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(CRANK, 0));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(CRANK);
        }

        @Override
        public int production(BlockState state, ServerWorld world, BlockPos pos) {
            return state.get(CRANK) > 0 ? OUTPUT : 0;
        }

        @Override
        protected void step(BlockState state, ServerWorld world, BlockPos pos) {
            int c = state.get(CRANK);
            if (c > 0) {
                world.setBlockState(pos, state.with(CRANK, c - 1), Block.NOTIFY_LISTENERS);
            }
        }

        @Override
        protected ActionResult use(BlockState state, World world, BlockPos pos, PlayerEntity player) {
            if (world.isClient()) return ActionResult.SUCCESS;
            world.setBlockState(pos, state.with(CRANK, 10), Block.NOTIFY_ALL);
            player.addExhaustion(0.3f);
            world.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.5f, 1.4f);
            player.sendMessage(Text.literal("§aВы крутите ручку: " + OUTPUT + " Вт на 10 секунд"), true);
            return ActionResult.SUCCESS;
        }
    }

    /** Солнечная панель: 40 Вт днём под открытым небом, 20 Вт в дождь. */
    public static class SolarPanelBlock extends ActiveElectricBlock {
        public SolarPanelBlock(Settings settings) {
            super(settings);
        }

        @Override
        public int production(BlockState state, ServerWorld world, BlockPos pos) {
            BlockPos up = pos.up();
            if (!world.isSkyVisible(up)) return 0;
            int total = world.getLightLevel(up);                    // с учётом времени суток
            int block = world.getLightLevel(LightType.BLOCK, up);   // свет от факелов и т. п.
            if (total >= 12 && block < 12) {
                return world.isRaining() ? 20 : 40;
            }
            return 0;
        }
    }

    /** Ветряк: 30–120 Вт, зависит от высоты (с Y=70) и погоды. */
    public static class WindTurbineBlock extends ActiveElectricBlock {
        public WindTurbineBlock(Settings settings) {
            super(settings);
        }

        @Override
        public int production(BlockState state, ServerWorld world, BlockPos pos) {
            int y = pos.getY();
            if (y < 70 || !world.isSkyVisible(pos.up())) return 0;
            int w = Math.min(90, 30 + (y - 70));
            if (world.isRaining()) w = w * 3 / 2;
            return Math.min(120, w);
        }
    }

    // ============================================================ АККУМУЛЯТОР
    public static class BatteryBlock extends ActiveElectricBlock {
        public static final IntProperty CHARGE = IntProperty.of("charge", 0, ElectricNetwork.BATTERY_MAX);

        public BatteryBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(CHARGE, 0));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(CHARGE);
        }

        @Override
        public boolean isBattery() {
            return true;
        }

        @Override
        protected ActionResult use(BlockState state, World world, BlockPos pos, PlayerEntity player) {
            if (world.isClient()) return ActionResult.SUCCESS;
            int c = state.get(CHARGE);
            int joules = c * ElectricNetwork.STEP_JOULES;
            int max = ElectricNetwork.BATTERY_MAX * ElectricNetwork.STEP_JOULES;
            player.sendMessage(Text.literal("§bЗаряд: " + joules + " / " + max + " Дж (" + (c * 100 / ElectricNetwork.BATTERY_MAX) + "%)"), true);
            return ActionResult.SUCCESS;
        }
    }

    // ============================================================ ПОТРЕБИТЕЛИ
    public static class ConsumerBlock extends ActiveElectricBlock {
        public static final BooleanProperty POWERED = Properties.POWERED;
        private final int watts;

        protected ConsumerBlock(Settings settings, int watts) {
            super(settings);
            this.watts = watts;
            setDefaultState(getStateManager().getDefaultState().with(POWERED, false));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(POWERED);
        }

        @Override
        public int demand(BlockState state) {
            return watts;
        }

        @Override
        public BlockState withPowered(BlockState state, boolean powered) {
            return state.with(POWERED, powered);
        }
    }

    /** Лампа: 10 Вт, свет 15. */
    public static class LampBlock extends ConsumerBlock {
        public LampBlock(Settings settings) {
            super(settings, 10);
        }
    }

    /** Обогреватель: 50 Вт, топит снег и лёд в радиусе 3, согревает игроков. */
    public static class HeaterBlock extends ConsumerBlock {
        public HeaterBlock(Settings settings) {
            super(settings, 50);
        }

        @Override
        protected void step(BlockState state, ServerWorld world, BlockPos pos) {
            if (!state.get(POWERED)) return;
            Random r = world.getRandom();
            for (int i = 0; i < 8; i++) {
                BlockPos p = pos.add(r.nextInt(7) - 3, r.nextInt(7) - 3, r.nextInt(7) - 3);
                BlockState b = world.getBlockState(p);
                if (b.isOf(Blocks.SNOW) || b.isOf(Blocks.SNOW_BLOCK) || b.isOf(Blocks.POWDER_SNOW)) {
                    world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
                } else if (b.isOf(Blocks.ICE)) {
                    world.setBlockState(p, Blocks.WATER.getDefaultState(), Block.NOTIFY_ALL);
                }
            }
            Vec3d center = Vec3d.ofCenter(pos);
            for (ServerPlayerEntity pl : world.getPlayers()) {
                if (pl.squaredDistanceTo(center) < 25.0) {
                    pl.setFrozenTicks(0);
                }
            }
        }
    }

    /** Сирена: 10 Вт, звонит раз в секунду. */
    public static class SirenBlock extends ConsumerBlock {
        public SirenBlock(Settings settings) {
            super(settings, 10);
        }

        @Override
        protected void step(BlockState state, ServerWorld world, BlockPos pos) {
            if (state.get(POWERED)) {
                world.playSound(null, pos, SoundEvents.BLOCK_BELL_USE, SoundCategory.BLOCKS, 2.0f, 1.5f);
            }
        }
    }

    /** Электрозабор: 40 Вт, бьёт током всех живых существ рядом. */
    public static class ShockFenceBlock extends ConsumerBlock {
        public ShockFenceBlock(Settings settings) {
            super(settings, 40);
        }

        @Override
        protected int tickInterval() {
            return 10;
        }

        @Override
        protected void step(BlockState state, ServerWorld world, BlockPos pos) {
            if (!state.get(POWERED)) return;
            Box area = new Box(pos).expand(0.4);
            for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, area, entity -> true)) {
                e.damage(world, world.getDamageSources().generic(), 2.0f);
            }
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    4, 0.3, 0.3, 0.3, 0.1);
        }
    }

    /** Реле: 5 Вт, при питании выдаёт сигнал редстоуна 15. */
    public static class RelayBlock extends ConsumerBlock {
        public RelayBlock(Settings settings) {
            super(settings, 5);
        }

        @Override
        protected boolean emitsRedstonePower(BlockState state) {
            return true;
        }

        @Override
        protected int getWeakRedstonePower(BlockState state, BlockView world, BlockPos pos, Direction direction) {
            return state.get(POWERED) ? 15 : 0;
        }
    }
}
