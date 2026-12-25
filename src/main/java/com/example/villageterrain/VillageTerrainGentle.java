package com.example.villageterrain;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VillageTerrainGentle implements ModInitializer {
    public static final String MOD_ID = "villageterrain";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Village Terrain Gentle loaded. Village structures will keep their planned positions while their supporting terrain is shaped.");
    }
}
