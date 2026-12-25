package com.gregtechceu.gtceu.common.network.packets;

import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructurePartCells;
import com.gregtechceu.gtceu.uiwidgets.structure.PartCellsOverlay;

import com.lowdragmc.lowdraglib.networking.IHandlerContext;
import com.lowdragmc.lowdraglib.networking.IPacket;

import net.minecraft.network.FriendlyByteBuf;

public class SPacketPartCells implements IPacket {

    private StructurePartCells.Result result;

    public SPacketPartCells() {}

    public SPacketPartCells(StructurePartCells.Result result) {
        this.result = result;
    }

    @Override
    public void encode(FriendlyByteBuf buf) {
        result.write(buf);
    }

    @Override
    public void decode(FriendlyByteBuf buf) {
        result = StructurePartCells.Result.read(buf);
    }

    @Override
    public void execute(IHandlerContext handler) {
        if (result != null) PartCellsOverlay.show(result);
    }
}
