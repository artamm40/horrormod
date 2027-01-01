package com.blinddweller.world;

import com.blinddweller.BlindDweller;
import net.minecraft.core.Holder;
import net.minecraft.data.worldgen.features.FeatureUtils;
import net.minecraft.data.worldgen.placement.PlacementUtils;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.EnvironmentScanPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.RandomOffsetPlacement;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.world.BiomeLoadingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/** Where the cave places turn up. */
public final class Spread {
    private static Holder<PlacedFeature> ruins;

    @Mod.EventBusSubscriber(modid = BlindDweller.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            event.enqueueWork(() -> {
                var configured = FeatureUtils.register("blinddweller:ruins", BlindDweller.RUINS.get(), NoneFeatureConfiguration.INSTANCE);
                ruins = PlacementUtils.register("blinddweller:ruins", configured,
                        RarityFilter.onAverageOnceEvery(8), CountPlacement.of(10), InSquarePlacement.spread(),
                        HeightRangePlacement.uniform(VerticalAnchor.absolute(-52), VerticalAnchor.absolute(40)),
                        EnvironmentScanPlacement.scanningFor(Direction.DOWN, BlockPredicate.solid(),
                                BlockPredicate.matchesBlocks(java.util.List.of(Blocks.AIR, Blocks.CAVE_AIR)), 12),
                        RandomOffsetPlacement.vertical(net.minecraft.util.valueproviders.ConstantInt.of(1)), BiomeFilter.biome());
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlindDweller.ID)
    public static final class Biomes {
        @SubscribeEvent
        public static void add(BiomeLoadingEvent event) {
            if (ruins == null || event.getCategory() == Biome.BiomeCategory.NETHER
                    || event.getCategory() == Biome.BiomeCategory.THEEND || event.getCategory() == Biome.BiomeCategory.NONE) return;
            event.getGeneration().addFeature(GenerationStep.Decoration.UNDERGROUND_DECORATION, ruins);
        }
    }
}
