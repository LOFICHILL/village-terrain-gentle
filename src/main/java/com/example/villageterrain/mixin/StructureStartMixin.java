package com.example.villageterrain.mixin;

import com.example.villageterrain.worldgen.VillageTerrainShaper;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(StructureStart.class)
public abstract class StructureStartMixin {
    @Shadow
    public abstract Structure getStructure();

    @Shadow
    public abstract List<StructurePiece> getChildren();

    @Inject(method = "place", at = @At("HEAD"))
    private void villageterrain$shapeVillageGround(
            StructureWorldAccess world,
            StructureAccessor structureAccessor,
            ChunkGenerator chunkGenerator,
            Random random,
            BlockBox chunkBox,
            ChunkPos chunkPos,
            CallbackInfo callbackInfo
    ) {
        Registry<Structure> structures = structureAccessor.getRegistryManager().get(RegistryKeys.STRUCTURE);
        if (!structures.getEntry(this.getStructure()).isIn(StructureTags.VILLAGE)) {
            return;
        }

        VillageTerrainShaper.shape(world, this.getChildren(), chunkBox);
    }
}
