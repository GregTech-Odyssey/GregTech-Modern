package com.gregtechceu.gtceu.integration.map.team;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * FTB Teams 可选依赖桥接。仅在 {@code GTCEu.Mods.isFTBTeamsLoaded()} 为真时加载此类，
 * 避免未安装 FTB Teams 时触发类加载失败。
 */
final class FTBTeamsBridge implements TeamResolver {

    private static final FTBTeamsBridge INSTANCE = new FTBTeamsBridge();

    private static boolean eventsRegistered;

    private FTBTeamsBridge() {}

    static TeamResolver init() {
        if (!eventsRegistered) {
            eventsRegistered = true;

            TeamEvent.PLAYER_LOGGED_IN.register(event -> {
                ServerPlayer player = event.getPlayer();
                if (player == null) return;
                TeamProspectingService.onTeamLogin(player, extractPartyTeamId(event.getTeam()));
            });

            TeamEvent.PLAYER_CHANGED.register(event -> {
                ServerPlayer player = event.getPlayer();
                if (player == null) return;
                TeamProspectingService.onTeamChanged(player, extractPartyTeamId(event.getTeam()));
            });

            TeamEvent.DELETED.register(event -> {
                Team team = event.getTeam();
                if (team != null && team.isPartyTeam()) {
                    TeamProspectingService.onTeamDeleted(team.getId());
                }
            });
        }
        return INSTANCE;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public @Nullable UUID getPartyTeamId(MinecraftServer server, UUID playerId) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) return null;
        Team team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(playerId).orElse(null);
        return extractPartyTeamId(team);
    }

    @Override
    public void collectOnlineMembers(MinecraftServer server, UUID teamId, ObjectArrayList<UUID> out) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) return;
        Team team = FTBTeamsAPI.api().getManager().getTeamByID(teamId).orElse(null);
        if (team == null || !team.isValid() || !team.isPartyTeam()) return;
        for (ServerPlayer member : team.getOnlineMembers()) {
            if (member == null || member.hasDisconnected()) continue;
            if (!team.getRankForPlayer(member.getUUID()).isMemberOrBetter()) continue;
            out.add(member.getUUID());
        }
    }

    @Nullable
    private static UUID extractPartyTeamId(@Nullable Team team) {
        if (team == null || !team.isValid() || !team.isPartyTeam()) return null;
        return team.getId();
    }
}
