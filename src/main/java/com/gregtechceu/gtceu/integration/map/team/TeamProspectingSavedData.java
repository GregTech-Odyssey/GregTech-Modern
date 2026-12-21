package com.gregtechceu.gtceu.integration.map.team;

import com.gregtechceu.gtceu.GTCEu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import com.gto.fastcollection.fastutil.O2OOpenCacheHashMap;
import com.gto.fastcollection.fastutil.OpenCacheHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 队伍探矿发现的服务端持久化存储。挂载在主世界数据存储下，按队伍 UUID、维度与资源类型分组保存，
 * 仅在首次写入或记录内容变化时标脏。
 */
public final class TeamProspectingSavedData extends SavedData {

    public static final String DATA_NAME = "gtceu_team_prospecting";
    public static final int FORMAT_VERSION = 1;

    private static final String KEY_VERSION = "version";
    private static final String KEY_TEAMS = "teams";
    private static final String KEY_TEAM = "team";
    private static final String KEY_DIMS = "dims";
    private static final String KEY_DIM = "dim";
    private static final String KEY_ORES = "ores";
    private static final String KEY_FLUIDS = "fluids";
    private static final String KEY_BEDROCK_ORES = "bedrock_ores";
    private static final String KEY_ID = "id";
    private static final String KEY_CHUNK = "chunk";
    private static final String KEY_CENTER = "center";
    private static final String KEY_DEF = "def";
    private static final String KEY_YIELD = "yield";
    private static final String KEY_LEFT = "left";

    private final O2OOpenCacheHashMap<UUID, TeamRecords> teams = new O2OOpenCacheHashMap<>();

    public static TeamProspectingSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                TeamProspectingSavedData::load,
                TeamProspectingSavedData::new,
                DATA_NAME);
    }

    public TeamProspectingSavedData() {}

    public boolean recordOreVein(UUID teamId, ResourceLocation dimId, OreVeinRecord record) {
        DimensionRecords dim = getOrCreateDimension(teamId, dimId);
        if (!dim.oreVeins.add(record)) return false;
        setDirty();
        return true;
    }

    public boolean recordBedrockFluid(UUID teamId, ResourceLocation dimId, long chunkPos, BedrockRecord record) {
        DimensionRecords dim = getOrCreateDimension(teamId, dimId);
        BedrockRecord prev = dim.bedrockFluids.get(chunkPos);
        if (record.equals(prev)) return false;
        dim.bedrockFluids.put(chunkPos, record);
        setDirty();
        return true;
    }

    public boolean recordBedrockOre(UUID teamId, ResourceLocation dimId, long chunkPos, BedrockRecord record) {
        DimensionRecords dim = getOrCreateDimension(teamId, dimId);
        BedrockRecord prev = dim.bedrockOres.get(chunkPos);
        if (record.equals(prev)) return false;
        dim.bedrockOres.put(chunkPos, record);
        setDirty();
        return true;
    }

    public boolean removeTeam(UUID teamId) {
        if (teams.remove(teamId) == null) return false;
        setDirty();
        return true;
    }

    @Nullable
    public TeamRecords getTeamRecords(UUID teamId) {
        return teams.get(teamId);
    }

    public boolean hasTeamRecords(UUID teamId) {
        TeamRecords records = teams.get(teamId);
        return records != null && !records.isEmpty();
    }

    /**
     * 为补发会话生成不可变维度快照，避免补发跨多 tick 时与实时写入冲突。
     */
    public ObjectArrayList<DimensionSnapshot> snapshotTeam(UUID teamId) {
        TeamRecords teamRecords = teams.get(teamId);
        if (teamRecords == null || teamRecords.dimensions.isEmpty()) {
            return new ObjectArrayList<>(0);
        }
        var result = new ObjectArrayList<DimensionSnapshot>(teamRecords.dimensions.size());
        var it = teamRecords.dimensions.object2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            var entry = it.next();
            ResourceLocation dimId = entry.getKey();
            DimensionRecords dim = entry.getValue();
            if (dim.isEmpty()) continue;

            OreVeinRecord[] ores = dim.oreVeins.isEmpty() ? EMPTY_ORES : dim.oreVeins.toArray(new OreVeinRecord[0]);
            long[] fluidChunks;
            BedrockRecord[] fluidRecords;
            int fluidCount = dim.bedrockFluids.size();
            if (fluidCount == 0) {
                fluidChunks = EMPTY_LONGS;
                fluidRecords = EMPTY_BEDROCK;
            } else {
                fluidChunks = new long[fluidCount];
                fluidRecords = new BedrockRecord[fluidCount];
                int i = 0;
                for (var fe : Long2ObjectMaps.fastIterable(dim.bedrockFluids)) {
                    fluidChunks[i] = fe.getLongKey();
                    fluidRecords[i] = fe.getValue();
                    i++;
                }
            }

            long[] bedrockOreChunks;
            BedrockRecord[] bedrockOreRecords;
            int bedrockOreCount = dim.bedrockOres.size();
            if (bedrockOreCount == 0) {
                bedrockOreChunks = EMPTY_LONGS;
                bedrockOreRecords = EMPTY_BEDROCK;
            } else {
                bedrockOreChunks = new long[bedrockOreCount];
                bedrockOreRecords = new BedrockRecord[bedrockOreCount];
                int i = 0;
                for (var be : Long2ObjectMaps.fastIterable(dim.bedrockOres)) {
                    bedrockOreChunks[i] = be.getLongKey();
                    bedrockOreRecords[i] = be.getValue();
                    i++;
                }
            }

            result.add(new DimensionSnapshot(dimId, ores, fluidChunks, fluidRecords, bedrockOreChunks, bedrockOreRecords));
        }
        return result;
    }

    private DimensionRecords getOrCreateDimension(UUID teamId, ResourceLocation dimId) {
        TeamRecords team = teams.get(teamId);
        if (team == null) {
            team = new TeamRecords();
            teams.put(teamId, team);
        }
        DimensionRecords dim = team.dimensions.get(dimId);
        if (dim == null) {
            dim = new DimensionRecords();
            team.dimensions.put(dimId, dim);
        }
        return dim;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag root) {
        root.putInt(KEY_VERSION, FORMAT_VERSION);
        ListTag teamList = new ListTag();
        var teamIt = teams.object2ObjectEntrySet().fastIterator();
        while (teamIt.hasNext()) {
            var teamEntry = teamIt.next();
            TeamRecords teamRecords = teamEntry.getValue();
            if (teamRecords.isEmpty()) continue;

            CompoundTag teamTag = new CompoundTag();
            teamTag.putString(KEY_TEAM, teamEntry.getKey().toString());
            ListTag dimList = new ListTag();

            var dimIt = teamRecords.dimensions.object2ObjectEntrySet().fastIterator();
            while (dimIt.hasNext()) {
                var dimEntry = dimIt.next();
                DimensionRecords dim = dimEntry.getValue();
                if (dim.isEmpty()) continue;

                CompoundTag dimTag = new CompoundTag();
                dimTag.putString(KEY_DIM, dimEntry.getKey().toString());

                if (!dim.oreVeins.isEmpty()) {
                    ListTag oreList = new ListTag();
                    for (OreVeinRecord ore : dim.oreVeins) {
                        CompoundTag oreTag = new CompoundTag();
                        oreTag.putString(KEY_ID, ore.id().toString());
                        oreTag.putLong(KEY_CHUNK, ore.originChunk());
                        oreTag.putLong(KEY_CENTER, ore.center());
                        oreTag.putString(KEY_DEF, ore.definitionId().toString());
                        oreList.add(oreTag);
                    }
                    dimTag.put(KEY_ORES, oreList);
                }

                if (!dim.bedrockFluids.isEmpty()) {
                    dimTag.put(KEY_FLUIDS, saveBedrockMap(dim.bedrockFluids));
                }

                if (!dim.bedrockOres.isEmpty()) {
                    dimTag.put(KEY_BEDROCK_ORES, saveBedrockMap(dim.bedrockOres));
                }

                dimList.add(dimTag);
            }

            if (!dimList.isEmpty()) {
                teamTag.put(KEY_DIMS, dimList);
                teamList.add(teamTag);
            }
        }
        root.put(KEY_TEAMS, teamList);
        return root;
    }

    private static ListTag saveBedrockMap(Long2ObjectOpenHashMap<BedrockRecord> map) {
        ListTag list = new ListTag();
        for (var entry : Long2ObjectMaps.fastIterable(map)) {
            BedrockRecord record = entry.getValue();
            CompoundTag tag = new CompoundTag();
            tag.putLong(KEY_CHUNK, entry.getLongKey());
            tag.putString(KEY_DEF, record.definitionId().toString());
            tag.putInt(KEY_YIELD, record.yield());
            tag.putInt(KEY_LEFT, record.left());
            list.add(tag);
        }
        return list;
    }

    public static TeamProspectingSavedData load(CompoundTag root) {
        TeamProspectingSavedData data = new TeamProspectingSavedData();
        if (!root.isEmpty()) {
            int version = root.getInt(KEY_VERSION);
            if (version != FORMAT_VERSION) {
                GTCEu.LOGGER.warn("Team prospecting saved data uses format version {}, current is {}", version, FORMAT_VERSION);
            }
        }

        ListTag teamList = root.getList(KEY_TEAMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < teamList.size(); i++) {
            CompoundTag teamTag = teamList.getCompound(i);
            String teamStr = teamTag.getString(KEY_TEAM);
            UUID teamId = parseUuid(teamStr);
            if (teamId == null) {
                GTCEu.LOGGER.warn("Skipping team prospecting entry with invalid team UUID '{}'", teamStr);
                continue;
            }

            ListTag dimList = teamTag.getList(KEY_DIMS, Tag.TAG_COMPOUND);
            TeamRecords teamRecords = new TeamRecords();
            for (int j = 0; j < dimList.size(); j++) {
                CompoundTag dimTag = dimList.getCompound(j);
                String dimStr = dimTag.getString(KEY_DIM);
                ResourceLocation dimId = ResourceLocation.tryParse(dimStr);
                if (dimId == null || dimStr.isEmpty()) {
                    GTCEu.LOGGER.warn("Skipping team {} dimension entry with invalid dimension id '{}'", teamId, dimStr);
                    continue;
                }

                DimensionRecords dim = new DimensionRecords();
                loadOres(teamId, dimId, dimTag.getList(KEY_ORES, Tag.TAG_COMPOUND), dim.oreVeins);
                loadBedrock(teamId, dimId, KEY_FLUIDS, dimTag.getList(KEY_FLUIDS, Tag.TAG_COMPOUND), dim.bedrockFluids);
                loadBedrock(teamId, dimId, KEY_BEDROCK_ORES, dimTag.getList(KEY_BEDROCK_ORES, Tag.TAG_COMPOUND), dim.bedrockOres);

                if (!dim.isEmpty()) {
                    teamRecords.dimensions.put(dimId, dim);
                }
            }

            if (!teamRecords.isEmpty()) {
                data.teams.put(teamId, teamRecords);
            }
        }
        return data;
    }

    private static void loadOres(UUID teamId, ResourceLocation dimId, ListTag list, OpenCacheHashSet<OreVeinRecord> out) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            String idStr = tag.getString(KEY_ID);
            String defStr = tag.getString(KEY_DEF);
            ResourceLocation id = idStr.isEmpty() ? null : ResourceLocation.tryParse(idStr);
            ResourceLocation defId = defStr.isEmpty() ? null : ResourceLocation.tryParse(defStr);
            if (id == null || defId == null || !tag.contains(KEY_CHUNK, Tag.TAG_LONG) || !tag.contains(KEY_CENTER, Tag.TAG_LONG)) {
                GTCEu.LOGGER.warn("Skipping malformed team ore vein record for team {} in {} (id='{}', def='{}')",
                        teamId, dimId, idStr, defStr);
                continue;
            }
            out.add(new OreVeinRecord(id, tag.getLong(KEY_CHUNK), tag.getLong(KEY_CENTER), defId));
        }
    }

    private static void loadBedrock(UUID teamId, ResourceLocation dimId, String kind, ListTag list,
                                    Long2ObjectOpenHashMap<BedrockRecord> out) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            String defStr = tag.getString(KEY_DEF);
            ResourceLocation defId = defStr.isEmpty() ? null : ResourceLocation.tryParse(defStr);
            if (defId == null || !tag.contains(KEY_CHUNK, Tag.TAG_LONG) ||
                    !tag.contains(KEY_YIELD, Tag.TAG_INT) || !tag.contains(KEY_LEFT, Tag.TAG_INT)) {
                GTCEu.LOGGER.warn("Skipping malformed team {} record for team {} in {} (def='{}')",
                        kind, teamId, dimId, defStr);
                continue;
            }
            out.put(tag.getLong(KEY_CHUNK), new BedrockRecord(defId, tag.getInt(KEY_YIELD), tag.getInt(KEY_LEFT)));
        }
    }

    @Nullable
    private static UUID parseUuid(String value) {
        if (value == null || value.length() != 36) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static final OreVeinRecord[] EMPTY_ORES = new OreVeinRecord[0];
    private static final long[] EMPTY_LONGS = new long[0];
    private static final BedrockRecord[] EMPTY_BEDROCK = new BedrockRecord[0];

    public static final class TeamRecords {

        public final O2OOpenCacheHashMap<ResourceLocation, DimensionRecords> dimensions = new O2OOpenCacheHashMap<>();

        public boolean isEmpty() {
            return dimensions.isEmpty();
        }
    }

    public static final class DimensionRecords {

        public final OpenCacheHashSet<OreVeinRecord> oreVeins = new OpenCacheHashSet<>();
        public final Long2ObjectOpenHashMap<BedrockRecord> bedrockFluids = new Long2ObjectOpenHashMap<>();
        public final Long2ObjectOpenHashMap<BedrockRecord> bedrockOres = new Long2ObjectOpenHashMap<>();

        public boolean isEmpty() {
            return oreVeins.isEmpty() && bedrockFluids.isEmpty() && bedrockOres.isEmpty();
        }
    }

    public record DimensionSnapshot(ResourceLocation dimId, OreVeinRecord[] oreVeins,
                                    long[] fluidChunks, BedrockRecord[] fluidRecords,
                                    long[] bedrockOreChunks, BedrockRecord[] bedrockOreRecords) {}
}
