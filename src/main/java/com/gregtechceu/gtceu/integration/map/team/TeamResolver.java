package com.gregtechceu.gtceu.integration.map.team;

import net.minecraft.server.MinecraftServer;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 服务端多人队伍解析边界。未安装 FTB Teams 时退化为 {@link #NONE}。
 */
public interface TeamResolver {

    TeamResolver NONE = new TeamResolver() {

        @Override
        public boolean isEnabled() {
            return false;
        }

        @Override
        public @Nullable UUID getPartyTeamId(MinecraftServer server, UUID playerId) {
            return null;
        }

        @Override
        public void collectOnlineMembers(MinecraftServer server, UUID teamId, ObjectArrayList<UUID> out) {}
    };

    boolean isEnabled();

    /** 返回玩家当前所属的多人队伍 UUID；未加入多人队伍或队伍无效时返回 {@code null}。 */
    @Nullable
    UUID getPartyTeamId(MinecraftServer server, UUID playerId);

    /** 收集指定多人队伍中当前在线的正式成员 UUID（含跨维度成员，排除盟友与访客）。 */
    void collectOnlineMembers(MinecraftServer server, UUID teamId, ObjectArrayList<UUID> out);
}
