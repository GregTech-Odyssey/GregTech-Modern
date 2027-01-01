package com.gregtechceu.gtceu.common.network.packets.prospecting;

import com.gregtechceu.gtceu.integration.map.team.TeamProspectingService;

import com.lowdragmc.lowdraglib.networking.IHandlerContext;
import com.lowdragmc.lowdraglib.networking.IPacket;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * 客户端在本地探矿缓存加载完成后发送的就绪信号。不携带客户端声明的队伍或权限数据，
 * 服务端仅依据发送者连接与服务端权威队伍状态启动补发。
 */
public final class CPacketProspectCacheReady implements IPacket {

    private boolean reset;

    public CPacketProspectCacheReady() {}

    public CPacketProspectCacheReady(boolean reset) {
        this.reset = reset;
    }

    @Override
    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(reset);
    }

    @Override
    public void decode(FriendlyByteBuf buf) {
        reset = buf.readBoolean();
    }

    @Override
    public void execute(IHandlerContext handler) {
        ServerPlayer player = handler.getPlayer();
        if (player == null) return;
        TeamProspectingService.onClientCacheReady(player, reset);
    }
}
