package com.gregtechceu.gtceu.common.network;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.network.packets.*;
import com.gregtechceu.gtceu.common.network.packets.prospecting.CPacketProspectCacheReady;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketProspectBedrockFluid;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketProspectBedrockOre;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketProspectOre;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketTeamProspectBatch;

import com.lowdragmc.lowdraglib.networking.INetworking;
import com.lowdragmc.lowdraglib.networking.forge.LDLNetworkingImpl;

public class GTNetwork {

    public static final INetworking NETWORK = LDLNetworkingImpl.createNetworking(GTCEu.id("network"), "0.0.2");

    public static void init() {
        NETWORK.registerC2S(CPacketKeysPressed.class);
        NETWORK.registerC2S(CPacketSprayCanAction.class);
        NETWORK.registerC2S(CPacketBuildUpload.class);
        NETWORK.registerC2S(CPacketStructureBuild.class);
        NETWORK.registerC2S(CPacketCarriedStock.class);
        NETWORK.registerC2S(CPacketToolSetting.class);

        NETWORK.registerS2C(SPacketProspectOre.class);
        NETWORK.registerS2C(SPacketProspectBedrockFluid.class);
        NETWORK.registerS2C(SPacketProspectBedrockOre.class);
        NETWORK.registerS2C(SPacketSendWorldID.class);
        NETWORK.registerS2C(SCPacketUpdateActiveBlock.class);
        NETWORK.registerS2C(SPacketCarriedStock.class);
        NETWORK.registerS2C(SPacketPartCells.class);

        // 追加在末尾以保持既有包 ID 顺序；协议版本已升至 0.0.2 以在握手期拦截客户端/服务端版本不匹配
        NETWORK.registerC2S(CPacketProspectCacheReady.class);
        NETWORK.registerS2C(SPacketTeamProspectBatch.class);
    }
}
