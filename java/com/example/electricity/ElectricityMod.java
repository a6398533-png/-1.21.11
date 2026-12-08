package com.example.electricity;

import net.fabricmc.api.ModInitializer;

public class ElectricityMod implements ModInitializer {
    public static final String MOD_ID = "electricity";

    @Override
    public void onInitialize() {
        ModBlocks.init();
    }
}
