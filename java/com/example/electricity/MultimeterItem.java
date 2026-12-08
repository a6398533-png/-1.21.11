package com.example.electricity;

import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Locale;

/** Мультиметр: ПКМ по электрическому блоку показывает данные сети. */
public class MultimeterItem extends Item {
    public MultimeterItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        if (!(world.getBlockState(pos).getBlock() instanceof ElectricBlock)) {
            return ActionResult.PASS;
        }
        if (world instanceof ServerWorld sw && context.getPlayer() != null) {
            ElectricNetwork.Stats st = ElectricNetwork.stats(sw, pos);
            context.getPlayer().sendMessage(Text.literal(format(st)), false);
        }
        return ActionResult.SUCCESS;
    }

    private static String format(ElectricNetwork.Stats st) {
        if (st.nodes() == 0) {
            return "§6=== Электросеть ===\n§cЦепь разомкнута (рубильник выключен).";
        }
        String state = st.powered() ? "§aпитания достаточно" : "§cне хватает мощности!";
        int pct = st.capacity() == 0 ? 0 : st.stored() * 100 / st.capacity();
        return String.format(Locale.ROOT,
                "§6=== Электросеть ===\n"
                        + "§fБлоков в сети: §e%d\n"
                        + "§fВыработка: §a%d Вт\n"
                        + "§fПотребление: §c%d Вт\n"
                        + "§fАккумуляторы: §b%d шт., %d / %d Дж (%d%%)\n"
                        + "§fСостояние: %s",
                st.nodes(), st.production(), st.demand(),
                st.batteries(), st.stored(), st.capacity(), pct, state);
    }
}
