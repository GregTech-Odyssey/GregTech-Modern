package com.gregtechceu.gtceu.integration.map.team;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.worldgen.GTOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.bedrockfluid.BedrockFluidDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.bedrockore.BedrockOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.network.GTNetwork;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketTeamProspectBatch;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 队伍探矿共享的服务端入口。未安装 FTB Teams 时所有方法退化为空操作。
 */
public final class TeamProspectingService {

    private static TeamResolver resolver = TeamResolver.NONE;
    @Nullable
    private static MinecraftServer activeServer;
    @Nullable
    private static UUID readyHost;
    @Nullable
    private static TeamProspectingCoordinator coordinator;

    private static final TeamProspectingCoordinator.DefinitionIdLookup REGISTRY_IDS = new TeamProspectingCoordinator.DefinitionIdLookup() {

        @Override
        public int oreVeinId(ResourceLocation definitionId) {
            GTOreDefinition def = GTRegistries.ORE_VEINS.get(definitionId);
            return def == null ? -1 : GTRegistries.ORE_VEINS.getId(def);
        }

        @Override
        public int bedrockFluidId(ResourceLocation definitionId) {
            BedrockFluidDefinition def = GTRegistries.BEDROCK_FLUID_DEFINITIONS.get(definitionId);
            return def == null ? -1 : GTRegistries.BEDROCK_FLUID_DEFINITIONS.getId(def);
        }

        @Override
        public int bedrockOreId(ResourceLocation definitionId) {
            BedrockOreDefinition def = GTRegistries.BEDROCK_ORE_DEFINITIONS.get(definitionId);
            return def == null ? -1 : GTRegistries.BEDROCK_ORE_DEFINITIONS.getId(def);
        }
    };

    private TeamProspectingService() {}

    public static void init() {
        if (GTCEu.Mods.isFTBTeamsLoaded()) {
            resolver = FTBTeamsBridge.init();
        } else {
            resolver = TeamResolver.NONE;
        }
    }

    public static void onServerStarting(MinecraftServer server) {
        clear();
        if (!resolver.isEnabled()) return;
        activeServer = server;
        if (server.isPublished()) startSharing(server);
    }

    private static void startSharing(MinecraftServer server) {
        TeamProspectingSavedData savedData = TeamProspectingSavedData.get(server);
        coordinator = new TeamProspectingCoordinator(
                savedData,
                new ServerTeamQuery(server, resolver),
                REGISTRY_IDS,
                (recipientId, packet) -> sendToPlayer(server, recipientId, packet));
    }

    public static void onServerTick(MinecraftServer server) {
        if (activeServer != server) return;
        if (coordinator == null) {
            if (!server.isPublished()) return;
            startSharing(server);
            // 开放局域网时房主已经登录，客户端不会再次发送缓存就绪信号。
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                UUID id = player.getUUID();
                coordinator.onTeamLogin(id, resolver.getPartyTeamId(server, id));
                if (id.equals(readyHost)) coordinator.onClientCacheReady(id);
            }
            readyHost = null;
        }
        coordinator.tick();
    }

    public static void onPlayerLoggedOut(ServerPlayer player) {
        if (player.getUUID().equals(readyHost)) readyHost = null;
        TeamProspectingCoordinator active = coordinator;
        if (active == null) return;
        active.onPlayerLoggedOut(player.getUUID());
    }

    public static void onClientCacheReady(ServerPlayer player, boolean reset) {
        if (activeServer == null || player instanceof FakePlayer) return;
        if (coordinator == null) {
            readyHost = player.getUUID();
            return;
        }
        if (reset) coordinator.onClientCacheReset(player.getUUID());
        else coordinator.onClientCacheReady(player.getUUID());
    }

    static void onTeamLogin(ServerPlayer player, @Nullable UUID partyTeamId) {
        TeamProspectingCoordinator active = coordinator;
        if (active == null || player instanceof FakePlayer) return;
        active.onTeamLogin(player.getUUID(), partyTeamId);
    }

    static void onTeamChanged(ServerPlayer player, @Nullable UUID newPartyTeamId) {
        TeamProspectingCoordinator active = coordinator;
        if (active == null || player instanceof FakePlayer) return;
        active.onTeamChanged(player.getUUID(), newPartyTeamId);
    }

    static void onTeamDeleted(UUID teamId) {
        TeamProspectingCoordinator active = coordinator;
        if (active != null) {
            active.onTeamDeleted(teamId);
        } else if (activeServer != null) {
            // 单人重进存档后，房主可能在再次开放局域网前解散原队伍。
            TeamProspectingSavedData.get(activeServer).removeTeam(teamId);
        }
    }

    public static void onOreVeinsDiscovered(ServerPlayer discoverer, ResourceKey<Level> dimension,
                                            List<GeneratedVeinMetadata> veins) {
        TeamProspectingCoordinator active = coordinator;
        if (active == null || veins.isEmpty() || discoverer instanceof FakePlayer) return;
        UUID discovererId = discoverer.getUUID();
        ResourceLocation dimId = dimension.location();
        for (int i = 0; i < veins.size(); i++) {
            OreVeinRecord record = OreVeinRecord.fromMetadata(veins.get(i));
            if (record != null) {
                active.recordOreVein(discovererId, dimId, record);
            }
        }
    }

    public static void onBedrockFluidDiscovered(ServerPlayer discoverer, ResourceKey<Level> dimension,
                                                int chunkX, int chunkZ, @Nullable ProspectorMode.FluidInfo fluidInfo) {
        TeamProspectingCoordinator active = coordinator;
        if (active == null || fluidInfo == null || discoverer instanceof FakePlayer) return;
        BedrockRecord record = BedrockRecord.fromFluidInfo(fluidInfo);
        if (record == null) return;
        active.recordBedrockFluid(discoverer.getUUID(), dimension.location(), ChunkPos.asLong(chunkX, chunkZ), record);
    }

    public static void onBedrockOreDiscovered(ServerPlayer discoverer, ResourceKey<Level> dimension,
                                              int chunkX, int chunkZ, @Nullable ProspectorMode.OreInfo[] oreInfos) {
        TeamProspectingCoordinator active = coordinator;
        if (active == null || oreInfos == null || oreInfos.length == 0 || discoverer instanceof FakePlayer) return;
        BedrockRecord record = BedrockRecord.fromOreInfos(oreInfos);
        if (record == null) return;
        active.recordBedrockOre(discoverer.getUUID(), dimension.location(), ChunkPos.asLong(chunkX, chunkZ), record);
    }

    public static void clear() {
        if (coordinator != null) {
            coordinator.clearRuntimeState();
            coordinator = null;
        }
        activeServer = null;
        readyHost = null;
    }

    private static void sendToPlayer(MinecraftServer server, UUID recipientId, SPacketTeamProspectBatch packet) {
        ServerPlayer player = server.getPlayerList().getPlayer(recipientId);
        if (player == null || player.hasDisconnected()) return;
        GTNetwork.NETWORK.sendToPlayer(packet, player);
    }

    private record ServerTeamQuery(MinecraftServer server, TeamResolver resolver)
            implements TeamProspectingCoordinator.TeamQuery {

        @Override
        public @Nullable UUID getPartyTeamId(UUID playerId) {
            return resolver.getPartyTeamId(server, playerId);
        }

        @Override
        public void collectOnlineMembers(UUID teamId, ObjectArrayList<UUID> out) {
            resolver.collectOnlineMembers(server, teamId, out);
        }

        @Override
        public boolean isOnline(UUID playerId) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            return player != null && !player.hasDisconnected();
        }
    }
}
