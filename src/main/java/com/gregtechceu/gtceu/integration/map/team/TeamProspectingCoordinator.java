package com.gregtechceu.gtceu.integration.map.team;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketTeamProspectBatch;

import net.minecraft.resources.ResourceLocation;

import com.gto.fastcollection.fastutil.O2OOpenCacheHashMap;
import com.gto.fastcollection.fastutil.OpenCacheHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 队伍探矿共享的服务端协调核心：负责实时增量合并、登录/入队分批限流补发、
 * 补发期间的新发现尾随合并以及换队/掉线/解散取消。
 */
public final class TeamProspectingCoordinator {

    public static final int DEFAULT_MAX_BYTES_PER_PACKET = 24 * 1024;
    public static final int DEFAULT_MAX_TOTAL_BYTES_PER_TICK = 64 * 1024;
    public static final int DEFAULT_MAX_ENTRIES_PER_PACKET = TeamProspectingBatchCodec.MAX_ENTRIES_PER_PACKET;
    private static final int MAX_REPLAY_CHECKS_PER_TICK = 8192;
    private static final int RESET_COOLDOWN_TICKS = 200;
    private static final int MIN_REMAINING_TICK_BYTES = 512;

    public interface TeamQuery {

        @Nullable
        UUID getPartyTeamId(UUID playerId);

        void collectOnlineMembers(UUID teamId, ObjectArrayList<UUID> out);

        boolean isOnline(UUID playerId);
    }

    public interface DefinitionIdLookup {

        int oreVeinId(ResourceLocation definitionId);

        int bedrockFluidId(ResourceLocation definitionId);

        int bedrockOreId(ResourceLocation definitionId);
    }

    @FunctionalInterface
    public interface PacketSink {

        void send(UUID recipientId, SPacketTeamProspectBatch packet);
    }

    private final TeamProspectingSavedData savedData;
    private final TeamQuery teamQuery;
    private final DefinitionIdLookup idLookup;
    private final PacketSink packetSink;
    private final int maxBytesPerPacket;
    private final int maxTotalBytesPerTick;
    private final int maxEntriesPerPacket;

    private final OpenCacheHashSet<UUID> readyPlayers = new OpenCacheHashSet<>();
    private final OpenCacheHashSet<UUID> teamReadyPlayers = new OpenCacheHashSet<>();
    private final O2OOpenCacheHashMap<UUID, ReplaySession> activeSessions = new O2OOpenCacheHashMap<>();
    private final O2OOpenCacheHashMap<UUID, ResetWindow> resetWindows = new O2OOpenCacheHashMap<>();
    private final ObjectArrayList<UUID> sessionOrder = new ObjectArrayList<>();
    private final O2OOpenCacheHashMap<UUID, TeamDelta> liveDeltas = new O2OOpenCacheHashMap<>();

    private final ObjectArrayList<UUID> memberBuffer = new ObjectArrayList<>();
    private final ObjectArrayList<UUID> liveRecipientsBuffer = new ObjectArrayList<>();

    private final OpenCacheHashSet<ResourceLocation> loggedUnknownOres = new OpenCacheHashSet<>();
    private final OpenCacheHashSet<ResourceLocation> loggedUnknownFluids = new OpenCacheHashSet<>();
    private final OpenCacheHashSet<ResourceLocation> loggedUnknownBedrockOres = new OpenCacheHashSet<>();

    private long oreSequence;
    private int replayCursor;
    private int remainingChecks;

    public TeamProspectingCoordinator(TeamProspectingSavedData savedData, TeamQuery teamQuery,
                                      DefinitionIdLookup idLookup, PacketSink packetSink) {
        this(savedData, teamQuery, idLookup, packetSink,
                DEFAULT_MAX_BYTES_PER_PACKET, DEFAULT_MAX_TOTAL_BYTES_PER_TICK, DEFAULT_MAX_ENTRIES_PER_PACKET);
    }

    public TeamProspectingCoordinator(TeamProspectingSavedData savedData, TeamQuery teamQuery,
                                      DefinitionIdLookup idLookup, PacketSink packetSink,
                                      int maxBytesPerPacket, int maxTotalBytesPerTick, int maxEntriesPerPacket) {
        if (maxBytesPerPacket <= 0 || maxTotalBytesPerTick <= 0 || maxEntriesPerPacket <= 0) {
            throw new IllegalArgumentException("Team prospecting budgets must be positive");
        }
        this.savedData = savedData;
        this.teamQuery = teamQuery;
        this.idLookup = idLookup;
        this.packetSink = packetSink;
        this.maxBytesPerPacket = maxBytesPerPacket;
        this.maxTotalBytesPerTick = maxTotalBytesPerTick;
        this.maxEntriesPerPacket = Math.min(maxEntriesPerPacket, TeamProspectingBatchCodec.MAX_ENTRIES_PER_PACKET);
    }

    /// Discovery entry points

    public boolean recordOreVein(UUID discoverer, ResourceLocation dimId, OreVeinRecord record) {
        UUID teamId = teamQuery.getPartyTeamId(discoverer);
        if (teamId == null) return false;
        if (!savedData.recordOreVein(teamId, dimId, record)) return false;
        getOrCreateLiveDelta(teamId).addOre(dimId, record, discoverer, ++oreSequence);
        return true;
    }

    public boolean recordBedrockFluid(UUID discoverer, ResourceLocation dimId, long chunkPos, BedrockRecord record) {
        UUID teamId = teamQuery.getPartyTeamId(discoverer);
        if (teamId == null) return false;
        if (!savedData.recordBedrockFluid(teamId, dimId, chunkPos, record)) return false;
        getOrCreateLiveDelta(teamId).putFluid(dimId, chunkPos, record, discoverer);
        return true;
    }

    public boolean recordBedrockOre(UUID discoverer, ResourceLocation dimId, long chunkPos, BedrockRecord record) {
        UUID teamId = teamQuery.getPartyTeamId(discoverer);
        if (teamId == null) return false;
        if (!savedData.recordBedrockOre(teamId, dimId, chunkPos, record)) return false;
        getOrCreateLiveDelta(teamId).putBedrockOre(dimId, chunkPos, record, discoverer);
        return true;
    }

    /// Lifecycle hooks

    public void onTeamLogin(UUID playerId, @Nullable UUID partyTeamId) {
        teamReadyPlayers.add(playerId);
        if (!readyPlayers.contains(playerId)) return;
        startOrRestartReplay(playerId, partyTeamId);
    }

    public void onClientCacheReady(UUID playerId) {
        if (!readyPlayers.add(playerId)) return;
        if (!teamReadyPlayers.contains(playerId)) return;
        startOrRestartReplay(playerId, teamQuery.getPartyTeamId(playerId));
    }

    // 普通就绪包仍然幂等。主动重置立即重放，冷却期内的多次清空合并到期末再补一次。
    void onClientCacheReset(UUID playerId) {
        if (!readyPlayers.contains(playerId) || !teamReadyPlayers.contains(playerId)) return;
        var window = resetWindows.get(playerId);
        if (window != null) {
            window.pending = true;
            return;
        }
        resetWindows.put(playerId, new ResetWindow());
        startOrRestartReplay(playerId, teamQuery.getPartyTeamId(playerId));
    }

    private void tickResetWindows() {
        var it = resetWindows.object2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            var entry = it.next();
            var window = entry.getValue();
            if (--window.remaining > 0) continue;
            if (!window.pending) {
                it.remove();
                continue;
            }
            window.remaining = RESET_COOLDOWN_TICKS;
            window.pending = false;
            var playerId = entry.getKey();
            startOrRestartReplay(playerId, teamQuery.getPartyTeamId(playerId));
        }
    }

    private static final class ResetWindow {

        int remaining = RESET_COOLDOWN_TICKS;
        boolean pending;
    }

    public void onTeamChanged(UUID playerId, @Nullable UUID newPartyTeamId) {
        resetWindows.remove(playerId);
        onTeamLogin(playerId, newPartyTeamId);
    }

    public void onTeamDeleted(UUID teamId) {
        liveDeltas.remove(teamId);
        for (int i = sessionOrder.size() - 1; i >= 0; i--) {
            UUID playerId = sessionOrder.get(i);
            ReplaySession session = activeSessions.get(playerId);
            if (session != null && session.teamId.equals(teamId)) {
                activeSessions.remove(playerId);
                sessionOrder.remove(i);
                if (i < replayCursor) replayCursor--;
            }
        }
        savedData.removeTeam(teamId);
    }

    public void onPlayerLoggedOut(UUID playerId) {
        resetWindows.remove(playerId);
        readyPlayers.remove(playerId);
        teamReadyPlayers.remove(playerId);
        cancelSession(playerId);
    }

    public boolean hasActiveReplay(UUID playerId) {
        return activeSessions.containsKey(playerId);
    }

    public int activeReplayCount() {
        return activeSessions.size();
    }

    public void clearRuntimeState() {
        resetWindows.clear();
        readyPlayers.clear();
        teamReadyPlayers.clear();
        activeSessions.clear();
        sessionOrder.clear();
        liveDeltas.clear();
        memberBuffer.clear();
        liveRecipientsBuffer.clear();
        loggedUnknownOres.clear();
        loggedUnknownFluids.clear();
        loggedUnknownBedrockOres.clear();
        oreSequence = 0;
        replayCursor = 0;
    }

    /// Tick processing

    public void tick() {
        if (!resetWindows.isEmpty()) tickResetWindows();
        if (liveDeltas.isEmpty() && activeSessions.isEmpty()) return;
        if (!liveDeltas.isEmpty()) {
            flushLiveDeltas();
        }
        if (!activeSessions.isEmpty()) {
            stepReplaySessions();
        }
    }

    private void flushLiveDeltas() {
        var teamIt = liveDeltas.object2ObjectEntrySet().fastIterator();
        while (teamIt.hasNext()) {
            var entry = teamIt.next();
            UUID teamId = entry.getKey();
            TeamDelta delta = entry.getValue();

            memberBuffer.clear();
            teamQuery.collectOnlineMembers(teamId, memberBuffer);
            if (memberBuffer.isEmpty()) continue;

            liveRecipientsBuffer.clear();
            for (int i = 0; i < memberBuffer.size(); i++) {
                UUID memberId = memberBuffer.get(i);
                ReplaySession session = activeSessions.get(memberId);
                if (session != null) {
                    if (session.teamId.equals(teamId)) {
                        session.enqueueLiveDelta(delta, memberId);
                        continue;
                    }
                    cancelSession(memberId);
                }
                if (readyPlayers.contains(memberId) && teamReadyPlayers.contains(memberId)) {
                    liveRecipientsBuffer.add(memberId);
                }
            }

            if (liveRecipientsBuffer.isEmpty()) continue;

            if (delta.singleDiscoverer != null) {
                if (liveRecipientsBuffer.size() == 1 && liveRecipientsBuffer.get(0).equals(delta.singleDiscoverer)) {
                    continue;
                }
                // 单发现者常见路径：只构建一次批次包并复用给所有其他在线队友
                var batches = buildDeltaPackets(delta, null);
                if (batches.isEmpty()) continue;
                for (int i = 0; i < liveRecipientsBuffer.size(); i++) {
                    UUID recipient = liveRecipientsBuffer.get(i);
                    if (recipient.equals(delta.singleDiscoverer)) continue;
                    for (int b = 0; b < batches.size(); b++) {
                        packetSink.send(recipient, batches.get(b));
                    }
                }
            } else {
                for (int i = 0; i < liveRecipientsBuffer.size(); i++) {
                    UUID recipient = liveRecipientsBuffer.get(i);
                    var batches = buildDeltaPackets(delta, recipient);
                    for (int b = 0; b < batches.size(); b++) {
                        packetSink.send(recipient, batches.get(b));
                    }
                }
            }
        }
        liveDeltas.clear();
    }

    private ObjectArrayList<SPacketTeamProspectBatch> buildDeltaPackets(TeamDelta delta, @Nullable UUID excludeDiscoverer) {
        var packets = new ObjectArrayList<SPacketTeamProspectBatch>();
        var dimIt = delta.dimensions.object2ObjectEntrySet().fastIterator();
        while (dimIt.hasNext()) {
            var dimEntry = dimIt.next();
            ResourceLocation dimId = dimEntry.getKey();
            DimensionDelta dim = dimEntry.getValue();
            int headerBytes = TeamProspectingBatchCodec.headerSize(dimId);

            if (!dim.ores.isEmpty()) {
                int initialCap = Math.min(dim.ores.size(), maxEntriesPerPacket);
                var batch = new ObjectArrayList<TeamProspectingBatchCodec.OreWireEntry>(initialCap);
                int batchBytes = headerBytes;
                for (int i = 0; i < dim.ores.size(); i++) {
                    var update = dim.ores.get(i);
                    if (excludeDiscoverer != null && excludeDiscoverer.equals(update.discoverer)) continue;
                    var wire = toOreWireEntry(update.record);
                    if (wire == null) continue;
                    int entryBytes = TeamProspectingBatchCodec.oreEntrySize(wire);
                    if (oversized(headerBytes, entryBytes, maxBytesPerPacket)) continue;
                    if (!batch.isEmpty() && (batch.size() >= maxEntriesPerPacket || batchBytes + entryBytes > maxBytesPerPacket)) {
                        packets.add(SPacketTeamProspectBatch.ofOreVeins(dimId, batch));
                        batch = new ObjectArrayList<>(initialCap);
                        batchBytes = headerBytes;
                    }
                    batch.add(wire);
                    batchBytes += entryBytes;
                }
                if (!batch.isEmpty()) {
                    packets.add(SPacketTeamProspectBatch.ofOreVeins(dimId, batch));
                }
            }

            if (!dim.fluids.isEmpty()) {
                appendBedrockDeltaPackets(packets, dimId, TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID,
                        dim.fluids, excludeDiscoverer, headerBytes);
            }
            if (!dim.bedrockOres.isEmpty()) {
                appendBedrockDeltaPackets(packets, dimId, TeamProspectingBatchCodec.TYPE_BEDROCK_ORE,
                        dim.bedrockOres, excludeDiscoverer, headerBytes);
            }
        }
        return packets;
    }

    private void appendBedrockDeltaPackets(ObjectArrayList<SPacketTeamProspectBatch> packets, ResourceLocation dimId,
                                           byte type, Long2ObjectOpenHashMap<BedrockUpdate> map,
                                           @Nullable UUID excludeDiscoverer, int headerBytes) {
        int initialCap = Math.min(map.size(), maxEntriesPerPacket);
        var batch = new ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry>(initialCap);
        int batchBytes = headerBytes;
        for (var entry : Long2ObjectMaps.fastIterable(map)) {
            BedrockUpdate update = entry.getValue();
            if (excludeDiscoverer != null && excludeDiscoverer.equals(update.discoverer)) continue;
            var wire = toBedrockWireEntry(type, entry.getLongKey(), update.record);
            if (wire == null) continue;
            int entryBytes = TeamProspectingBatchCodec.bedrockEntrySize(wire);
            if (oversized(headerBytes, entryBytes, maxBytesPerPacket)) continue;
            if (!batch.isEmpty() && (batch.size() >= maxEntriesPerPacket || batchBytes + entryBytes > maxBytesPerPacket)) {
                packets.add(createBedrockPacket(type, dimId, batch));
                batch = new ObjectArrayList<>(initialCap);
                batchBytes = headerBytes;
            }
            batch.add(wire);
            batchBytes += entryBytes;
        }
        if (!batch.isEmpty()) {
            packets.add(createBedrockPacket(type, dimId, batch));
        }
    }

    private static boolean oversized(int header, int entry, int limit) {
        if (header + entry <= limit) return false;
        GTCEu.LOGGER.warn("Skipping team prospecting entry: {} bytes including header exceeds {} byte limit", header + entry, limit);
        return true;
    }

    private void stepReplaySessions() {
        remainingChecks = MAX_REPLAY_CHECKS_PER_TICK;
        int remainingBytes = maxTotalBytesPerTick;
        int count = sessionOrder.size();
        if (count == 0) return;
        if (replayCursor >= count) replayCursor = 0;

        int visited = 0;
        while (visited < sessionOrder.size() && remainingBytes > 0 && remainingChecks > 0) {
            if (visited > 0 && remainingBytes < MIN_REMAINING_TICK_BYTES) break;
            if (replayCursor >= sessionOrder.size()) replayCursor = 0;
            UUID playerId = sessionOrder.get(replayCursor);
            ReplaySession session = activeSessions.get(playerId);
            if (session == null) {
                sessionOrder.remove(replayCursor);
                continue;
            }

            if (!teamQuery.isOnline(playerId)) {
                removeSessionAt(replayCursor, playerId);
                continue;
            }

            UUID currentTeam = teamQuery.getPartyTeamId(playerId);
            if (!session.teamId.equals(currentTeam)) {
                removeSessionAt(replayCursor, playerId);
                continue;
            }

            int packetBudget = Math.min(maxBytesPerPacket, remainingBytes);
            int sentBytes = stepSingleSession(session, packetBudget);
            if (session.deferred) {
                session.deferred = false;
                break;
            }
            if (sentBytes > 0) {
                remainingBytes -= sentBytes;
            }

            if (session.finished) {
                if (session.totalEntries > 0) {
                    long elapsedMs = (System.nanoTime() - session.startNanos) / 1_000_000L;
                    GTCEu.LOGGER.debug(
                            "Team prospecting replay finished for player {} (team {}): {} entries in {} packets, {} bytes (max packet {} bytes), {} ms",
                            session.playerId, session.teamId, session.totalEntries, session.packetsSent,
                            session.totalBytes, session.maxPacketBytes, elapsedMs);
                }
                removeSessionAt(replayCursor, playerId);
            } else {
                replayCursor++;
                visited++;
            }
        }
    }

    private int stepSingleSession(ReplaySession session, int byteBudget) {
        while (remainingChecks > 0) {
            if (session.dimIndex >= session.snapshots.size()) {
                if (session.pendingUpdates != null) {
                    session.snapshots = session.pendingUpdates.snapshot();
                    session.pendingUpdates = null;
                    session.dimIndex = 0;
                    session.phase = TeamProspectingBatchCodec.TYPE_ORE_VEIN;
                    session.entryIndex = 0;
                    continue;
                }
                session.finished = true;
                return 0;
            }

            TeamProspectingSavedData.DimensionSnapshot dim = session.snapshots.get(session.dimIndex);
            int headerBytes = TeamProspectingBatchCodec.headerSize(dim.dimId());

            if (session.phase == TeamProspectingBatchCodec.TYPE_ORE_VEIN) {
                var ores = dim.records().oreOrder;
                if (session.entryIndex >= dim.oreCount()) {
                    session.phase = TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID;
                    session.entryIndex = 0;
                    continue;
                }
                var batch = new ObjectArrayList<TeamProspectingBatchCodec.OreWireEntry>(
                        Math.min(dim.oreCount() - session.entryIndex, maxEntriesPerPacket));
                int batchBytes = headerBytes;
                while (session.entryIndex < dim.oreCount() && batch.size() < maxEntriesPerPacket && remainingChecks > 0) {
                    remainingChecks--;
                    var wire = toOreWireEntry(ores.get(session.entryIndex));
                    if (wire == null) {
                        session.entryIndex++;
                        continue;
                    }
                    int entryBytes = TeamProspectingBatchCodec.oreEntrySize(wire);
                    if (oversized(headerBytes, entryBytes, Math.min(maxBytesPerPacket, maxTotalBytesPerTick))) {
                        session.entryIndex++;
                        continue;
                    }
                    if (batchBytes + entryBytes > byteBudget) {
                        if (batch.isEmpty()) {
                            session.deferred = true;
                            return 0;
                        }
                        break;
                    }
                    batch.add(wire);
                    batchBytes += entryBytes;
                    session.entryIndex++;
                }
                if (session.entryIndex >= dim.oreCount()) {
                    session.phase = TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID;
                    session.entryIndex = 0;
                }
                if (!batch.isEmpty()) {
                    emitReplayPacket(session, SPacketTeamProspectBatch.ofOreVeins(dim.dimId(), batch), batchBytes, batch.size());
                    return batchBytes;
                }
                continue;
            }

            if (session.phase == TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID) {
                int sent = stepBedrockPhase(session, dim.dimId(), TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID,
                        dim.records().fluidChunks, dim.fluidCount(), dim.records().bedrockFluids, TeamProspectingBatchCodec.TYPE_BEDROCK_ORE, headerBytes, byteBudget);
                if (sent >= 0) return sent;
                continue;
            }

            int sent = stepBedrockPhase(session, dim.dimId(), TeamProspectingBatchCodec.TYPE_BEDROCK_ORE,
                    dim.records().oreChunks, dim.bedrockOreCount(), dim.records().bedrockOres, (byte) -1, headerBytes, byteBudget);
            if (sent >= 0) return sent;
        }
        return 0;
    }

    private int stepBedrockPhase(ReplaySession session, ResourceLocation dimId, byte type,
                                 LongArrayList chunks, int count, Long2ObjectOpenHashMap<BedrockRecord> records, byte nextPhase,
                                 int headerBytes, int byteBudget) {
        if (session.entryIndex >= count) {
            advanceAfterPhase(session, nextPhase);
            return -1;
        }
        var batch = new ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry>(
                Math.min(count - session.entryIndex, maxEntriesPerPacket));
        var pending = session.pendingUpdates == null ? null : session.pendingUpdates.dimensions.get(dimId);
        var updates = pending == null ? null :
                (type == TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID ? pending.bedrockFluids : pending.bedrockOres);
        int batchBytes = headerBytes;
        while (session.entryIndex < count && batch.size() < maxEntriesPerPacket && remainingChecks > 0) {
            remainingChecks--;
            long chunk = chunks.getLong(session.entryIndex);
            if (updates != null && updates.containsKey(chunk)) {
                session.entryIndex++;
                continue;
            }
            var wire = toBedrockWireEntry(type, chunk, records.get(chunk));
            if (wire == null) {
                session.entryIndex++;
                continue;
            }
            int entryBytes = TeamProspectingBatchCodec.bedrockEntrySize(wire);
            if (oversized(headerBytes, entryBytes, Math.min(maxBytesPerPacket, maxTotalBytesPerTick))) {
                session.entryIndex++;
                continue;
            }
            if (batchBytes + entryBytes > byteBudget) {
                if (batch.isEmpty()) {
                    session.deferred = true;
                    return 0;
                }
                break;
            }
            batch.add(wire);
            batchBytes += entryBytes;
            session.entryIndex++;
        }
        if (session.entryIndex >= count) {
            advanceAfterPhase(session, nextPhase);
        }
        if (!batch.isEmpty()) {
            emitReplayPacket(session, createBedrockPacket(type, dimId, batch), batchBytes, batch.size());
            return batchBytes;
        }
        return -1;
    }

    private static void advanceAfterPhase(ReplaySession session, byte nextPhase) {
        session.entryIndex = 0;
        if (nextPhase >= 0) {
            session.phase = nextPhase;
        } else {
            session.phase = TeamProspectingBatchCodec.TYPE_ORE_VEIN;
            session.dimIndex++;
        }
    }

    private void emitReplayPacket(ReplaySession session, SPacketTeamProspectBatch packet, int bytes, int entries) {
        packetSink.send(session.playerId, packet);
        session.packetsSent++;
        session.totalBytes += bytes;
        if (bytes > session.maxPacketBytes) session.maxPacketBytes = bytes;
        session.totalEntries += entries;
    }

    private void startOrRestartReplay(UUID playerId, @Nullable UUID partyTeamId) {
        cancelSession(playerId);
        if (partyTeamId == null) return;
        var records = savedData.getTeamRecords(partyTeamId);
        if (records == null || records.isEmpty()) return;
        activeSessions.put(playerId, new ReplaySession(playerId, partyTeamId, records.snapshot(), oreSequence));
        sessionOrder.add(playerId);
    }

    private void cancelSession(UUID playerId) {
        if (activeSessions.remove(playerId) != null) {
            int idx = sessionOrder.indexOf(playerId);
            if (idx >= 0) {
                sessionOrder.remove(idx);
                if (idx < replayCursor) replayCursor--;
            }
        }
    }

    private void removeSessionAt(int index, UUID playerId) {
        activeSessions.remove(playerId);
        sessionOrder.remove(index);
    }

    private TeamDelta getOrCreateLiveDelta(UUID teamId) {
        TeamDelta delta = liveDeltas.get(teamId);
        if (delta == null) {
            delta = new TeamDelta();
            liveDeltas.put(teamId, delta);
        }
        return delta;
    }

    @Nullable
    private TeamProspectingBatchCodec.OreWireEntry toOreWireEntry(OreVeinRecord record) {
        int defId = idLookup.oreVeinId(record.definitionId());
        if (defId < 0) {
            if (loggedUnknownOres.add(record.definitionId())) {
                GTCEu.LOGGER.warn("Skipping unknown ore vein definition '{}' during team prospecting sync", record.definitionId());
            }
            return null;
        }
        ResourceLocation customId = record.id().equals(record.definitionId()) ? null : record.id();
        return new TeamProspectingBatchCodec.OreWireEntry(defId, record.originChunk(), record.center(), customId);
    }

    @Nullable
    private TeamProspectingBatchCodec.BedrockWireEntry toBedrockWireEntry(byte type, long chunkPos, BedrockRecord record) {
        int defId;
        if (type == TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID) {
            defId = idLookup.bedrockFluidId(record.definitionId());
            if (defId < 0) {
                if (loggedUnknownFluids.add(record.definitionId())) {
                    GTCEu.LOGGER.warn("Skipping unknown bedrock fluid definition '{}' during team prospecting sync", record.definitionId());
                }
                return null;
            }
        } else {
            defId = idLookup.bedrockOreId(record.definitionId());
            if (defId < 0) {
                if (loggedUnknownBedrockOres.add(record.definitionId())) {
                    GTCEu.LOGGER.warn("Skipping unknown bedrock ore definition '{}' during team prospecting sync", record.definitionId());
                }
                return null;
            }
        }
        return new TeamProspectingBatchCodec.BedrockWireEntry(chunkPos, defId, record.yield(), record.left(), record.observedAt());
    }

    private static SPacketTeamProspectBatch createBedrockPacket(byte type, ResourceLocation dimId,
                                                                ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry> entries) {
        return type == TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID ? SPacketTeamProspectBatch.ofBedrockFluids(dimId, entries) : SPacketTeamProspectBatch.ofBedrockOres(dimId, entries);
    }

    /// Internal state holders

    private record OreUpdate(OreVeinRecord record, UUID discoverer, long sequence) {}

    private record BedrockUpdate(BedrockRecord record, UUID discoverer) {}

    private static final class TeamDelta {

        final O2OOpenCacheHashMap<ResourceLocation, DimensionDelta> dimensions = new O2OOpenCacheHashMap<>();
        @Nullable
        UUID singleDiscoverer;
        boolean multipleDiscoverers;

        void trackDiscoverer(UUID discoverer) {
            if (multipleDiscoverers) return;
            if (singleDiscoverer == null) {
                singleDiscoverer = discoverer;
            } else if (!singleDiscoverer.equals(discoverer)) {
                singleDiscoverer = null;
                multipleDiscoverers = true;
            }
        }

        DimensionDelta getOrCreateDim(ResourceLocation dimId) {
            DimensionDelta dim = dimensions.get(dimId);
            if (dim == null) {
                dim = new DimensionDelta();
                dimensions.put(dimId, dim);
            }
            return dim;
        }

        void addOre(ResourceLocation dimId, OreVeinRecord record, UUID discoverer, long sequence) {
            trackDiscoverer(discoverer);
            getOrCreateDim(dimId).ores.add(new OreUpdate(record, discoverer, sequence));
        }

        void putFluid(ResourceLocation dimId, long chunkPos, BedrockRecord record, UUID discoverer) {
            trackDiscoverer(discoverer);
            getOrCreateDim(dimId).fluids.put(chunkPos, new BedrockUpdate(record, discoverer));
        }

        void putBedrockOre(ResourceLocation dimId, long chunkPos, BedrockRecord record, UUID discoverer) {
            trackDiscoverer(discoverer);
            getOrCreateDim(dimId).bedrockOres.put(chunkPos, new BedrockUpdate(record, discoverer));
        }
    }

    private static final class DimensionDelta {

        // 普通矿脉在写入队伍记录时已经去重，增量只需按发现顺序追加。
        final ObjectArrayList<OreUpdate> ores = new ObjectArrayList<>();
        final Long2ObjectOpenHashMap<BedrockUpdate> fluids = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<BedrockUpdate> bedrockOres = new Long2ObjectOpenHashMap<>();
    }

    private static final class ReplaySession {

        final UUID playerId;
        final UUID teamId;
        final long startNanos = System.nanoTime();
        final long snapshotOreSequence;
        ObjectArrayList<TeamProspectingSavedData.DimensionSnapshot> snapshots;
        int dimIndex;
        byte phase = TeamProspectingBatchCodec.TYPE_ORE_VEIN;
        int entryIndex;
        @Nullable
        TeamProspectingSavedData.TeamRecords pendingUpdates;
        boolean deferred;
        boolean finished;
        int packetsSent;
        long totalBytes;
        int maxPacketBytes;
        int totalEntries;

        ReplaySession(UUID playerId, UUID teamId, ObjectArrayList<TeamProspectingSavedData.DimensionSnapshot> snapshots,
                      long snapshotOreSequence) {
            this.playerId = playerId;
            this.teamId = teamId;
            this.snapshots = snapshots;
            this.snapshotOreSequence = snapshotOreSequence;
        }

        void enqueueLiveDelta(TeamDelta delta, UUID recipientId) {
            var dimIt = delta.dimensions.object2ObjectEntrySet().fastIterator();
            while (dimIt.hasNext()) {
                var dimEntry = dimIt.next();
                ResourceLocation dimId = dimEntry.getKey();
                DimensionDelta dim = dimEntry.getValue();

                // 同一 tick 内，登录或入队前的发现已经包含在快照里，只补发之后的队友发现。
                for (int i = 0; i < dim.ores.size(); i++) {
                    var update = dim.ores.get(i);
                    if (update.sequence <= snapshotOreSequence || recipientId.equals(update.discoverer)) continue;
                    pendingDimension(dimId).oreOrder.add(update.record);
                }

                // 旧快照可能晚于本人扫描包到达，基岩数值也要给发现者补发最新值。
                for (var fe : Long2ObjectMaps.fastIterable(dim.fluids)) {
                    var target = pendingDimension(dimId);
                    if (target.bedrockFluids.put(fe.getLongKey(), fe.getValue().record) == null) target.fluidChunks.add(fe.getLongKey());
                }

                for (var be : Long2ObjectMaps.fastIterable(dim.bedrockOres)) {
                    var target = pendingDimension(dimId);
                    if (target.bedrockOres.put(be.getLongKey(), be.getValue().record) == null) target.oreChunks.add(be.getLongKey());
                }
            }
        }

        private TeamProspectingSavedData.DimensionRecords pendingDimension(ResourceLocation dimId) {
            if (pendingUpdates == null) pendingUpdates = new TeamProspectingSavedData.TeamRecords();
            return pendingUpdates.dimensions.computeIfAbsent(dimId, id -> new TeamProspectingSavedData.DimensionRecords());
        }
    }
}
