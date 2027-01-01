package com.gregtechceu.gtceu.common.network.packets;

import com.gregtechceu.gtceu.common.capability.WorldIDSaveData;
import com.gregtechceu.gtceu.common.machine.owner.MachineOwner;
import com.gregtechceu.gtceu.integration.map.ClientCacheManager;
import com.gregtechceu.gtceu.uiwidgets.structure.ReplaceScan;

import com.lowdragmc.lowdraglib.networking.IHandlerContext;
import com.lowdragmc.lowdraglib.networking.IPacket;

import net.minecraft.network.FriendlyByteBuf;

public class SPacketSendWorldID implements IPacket {

    private String worldId;
    private int breakPermissionLevel;

    @Override
    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(WorldIDSaveData.getWorldID());
        // 登录时附带终端预览所需的门槛，避免改变配置库要求两端完全相同的同步字段表。
        buf.writeVarInt(MachineOwner.breakPermissionLevel());
    }

    @Override
    public void decode(FriendlyByteBuf buf) {
        this.worldId = buf.readUtf();
        breakPermissionLevel = buf.isReadable() ? buf.readVarInt() : -1;
    }

    @Override
    public void execute(IHandlerContext handler) {
        ReplaceScan.setBreakPermissionLevel(breakPermissionLevel);
        ClientCacheManager.init(worldId);
    }

    public SPacketSendWorldID() {}
}
