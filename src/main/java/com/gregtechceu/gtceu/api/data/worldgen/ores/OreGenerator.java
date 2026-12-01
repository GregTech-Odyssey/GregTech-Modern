package com.gregtechceu.gtceu.api.data.worldgen.ores;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.worldgen.GTOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.IWorldGenLayer;
import com.gregtechceu.gtceu.api.data.worldgen.WorldGeneratorUtils;
import com.gregtechceu.gtceu.api.data.worldgen.generator.IndicatorGenerator;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.cache.server.ServerCache;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Responsible for (pre)generating ore veins.<br>
 * This does not actually place any of the ore's blocks, and delegates to the applicable vein generator.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class OreGenerator {

    public record VeinConfiguration(GeneratedVeinMetadata data, RandomSource random) {

        public RandomSource newRandom() {
            return new XoroshiroRandomSource(random.nextLong());
        }
    }

    public List<GeneratedVeinMetadata> generateMetadata(final WorldGenLevel level, ChunkGenerator chunkGenerator,
                                                        ChunkPos chunkPos) {
        var random = new XoroshiroRandomSource(level.getSeed() ^ chunkPos.toLong());
        BlockPos veinCenter = OreVeinUtil.getVeinCenter(chunkPos, random).orElse(null);
        if (veinCenter == null) return Collections.emptyList();

        var dimension = level.getLevel().dimension();
        var dimensionId = dimension.location();
        Holder<Biome> biome = level.getBiome(veinCenter);
        int gridSize = ConfigHolder.INSTANCE.worldgen.oreVeins.oreVeinGridSize;
        int gridX = Math.floorDiv(chunkPos.x, gridSize);
        int gridZ = Math.floorDiv(chunkPos.z, gridSize);

        List<GeneratedVeinMetadata> metadata = new ArrayList<>();
        for (IWorldGenLayer layer : WorldGeneratorUtils.WORLD_GEN_LAYERS.values()) {
            if (!layer.isApplicableForLevel(dimensionId)) continue;
            GTOreDefinition entry = getEntry(level, biome, random, layer);
            if (entry == null) continue;

            ResourceLocation id = GTRegistries.ORE_VEINS.getKey(entry);
            BlockPos origin = computeVeinOrigin(level, chunkGenerator, chunkPos, random, veinCenter, entry).orElse(null);
            if (origin == null) {
                logUnknownVeinOrigin(id, veinCenter);
                origin = veinCenter;
            }

            GeneratedVeinMetadata data = new GeneratedVeinMetadata(id, chunkPos, origin, entry);
            logVeinGeneration(data);
            ServerCache.instance.addVein(dimension, gridX, gridZ, data);
            metadata.add(data);
        }
        return metadata.isEmpty() ? Collections.emptyList() : metadata;
    }

    public List<GeneratedIndicators> generateIndicators(WorldGenLevel level, List<GeneratedVeinMetadata> metadata,
                                                        ChunkPos chunkPos) {
        return metadata.stream()
                .map(data -> new VeinConfiguration(data,
                        new XoroshiroRandomSource(level.getSeed() ^ chunkPos.toLong())))
                .map(config -> generateIndicators(config, chunkPos))
                .toList();
    }

    private GeneratedIndicators generateIndicators(VeinConfiguration config, ChunkPos chunkPos) {
        GTOreDefinition definition = config.data.definition();
        var generatedIndicators = new Long2ObjectOpenHashMap<List<OreIndicatorPlacer>>();
        for (IndicatorGenerator gen : definition.indicatorGenerators()) {
            for (var entry : Long2ObjectMaps.fastIterable(gen.generate(config.newRandom(), config.data))) {
                generatedIndicators.computeIfAbsent(entry.getLongKey(), k -> new ArrayList<>()).add(entry.getValue());
            }
        }

        return new GeneratedIndicators(chunkPos, generatedIndicators);
    }

    /**
     * Generates the vein for the specified chunk metadata.<br>
     * If the chunk is not located on one of the ore vein grid's intersections, no vein will be generated.
     *
     * <p>
     * Note that depending on the configured random offset, the actual center of the generated vein may be located
     * outside the specified origin chunk.
     *
     * @return The generated vein for the specified chunk metadata.<br>
     *         {@code Optional.empty()} if no vein exists at this chunk.
     */
    public List<GeneratedVein> generateOres(WorldGenLevel level, List<GeneratedVeinMetadata> metadata,
                                            ChunkPos chunkPos) {
        return metadata.stream()
                .map(data -> new VeinConfiguration(
                        data,
                        new XoroshiroRandomSource(level.getSeed() ^ chunkPos.toLong())))
                .flatMap(config -> generateOres(config, level, chunkPos).stream())
                .toList();
    }

    public Optional<GeneratedVein> generateOres(VeinConfiguration config, WorldGenLevel level, ChunkPos chunkPos) {
        GTOreDefinition definition = config.data.definition();
        Long2ObjectMap<SectionOreBlockPlacer> generatedVeins = definition.veinGenerator().generate(level, config.newRandom(), definition, config.data.center());

        if (generatedVeins.isEmpty()) {
            logEmptyVein(config);
            return Optional.empty();
        }

        return Optional.of(new GeneratedVein(chunkPos, definition.layer(), generatedVeins));
    }

    @Nullable
    private GTOreDefinition getEntry(WorldGenLevel level, Holder<Biome> biome, RandomSource random,
                                     IWorldGenLayer layer) {
        var cached = WorldGeneratorUtils.getCachedBiomeVeins(level.getLevel(), biome);
        List<WorldGeneratorUtils.WeightedVein> veins = new ArrayList<>(cached.size());
        for (int i = 0, size = cached.size(); i < size; i++) {
            var vein = cached.get(i);
            if (vein.vein().layer().equals(layer)) {
                veins.add(vein);
            }
        }
        var randomVein = GTUtil.getRandomItem(random, veins);
        return randomVein == null ? null : randomVein.vein();
    }

    private static Optional<BlockPos> computeVeinOrigin(WorldGenLevel level, ChunkGenerator generator, ChunkPos pos,
                                                        RandomSource random, BlockPos veinCenter,
                                                        GTOreDefinition entry) {
        int layerSeed = WorldGeneratorUtils.getWorldGenLayerKey(entry.layer())
                .map(String::hashCode)
                .orElse(0);
        var layeredRandom = new XoroshiroRandomSource(random.nextLong() ^ ((long) layerSeed));

        veinCenter = OreVeinUtil.getVeinCenter(pos, layeredRandom).orElse(veinCenter);
        return entry.range().getPositions(
                new PlacementContext(level, generator, Optional.empty()),
                layeredRandom, veinCenter).findFirst();
    }

    /////////////////////////////////////
    // ********* LOGGING *********//
    /////////////////////////////////////

    private static void logVeinGeneration(GeneratedVeinMetadata data) {
        if (ConfigHolder.INSTANCE.dev.debugWorldgen) {
            GTCEu.LOGGER.debug("Generating vein {} at {}", data.id(), data.center());
        }
    }

    private static void logEmptyVein(VeinConfiguration config) {
        if (ConfigHolder.INSTANCE.dev.debugWorldgen) {
            GTCEu.LOGGER.debug("No blocks generated for vein {} at {}", config.data.id(), config.data.center());
        }
    }

    private static void logUnknownVeinOrigin(ResourceLocation id, BlockPos veinCenter) {
        if (ConfigHolder.INSTANCE.dev.debugWorldgen) {
            GTCEu.LOGGER.debug("Cannot determine y coordinate for {} vein at {}", id, veinCenter);
        }
    }
}
