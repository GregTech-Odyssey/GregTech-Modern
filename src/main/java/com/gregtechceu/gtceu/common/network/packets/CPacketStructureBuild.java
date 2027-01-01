package com.gregtechceu.gtceu.common.network.packets;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuildUpload;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuilder;
import com.gregtechceu.gtceu.common.data.GTItems;

import com.lowdragmc.lowdraglib.networking.IHandlerContext;
import com.lowdragmc.lowdraglib.networking.IPacket;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collections;
import java.util.Set;

public class CPacketStructureBuild implements IPacket {

    private static final double MAX_DISTANCE_SQR = 64 * 64;

    private BlockPos pos = BlockPos.ZERO;
    private int[] values = new int[0];
    private int upload;
    private int flags;
    private long preview;
    private boolean[] demolishNodes = new boolean[0];
    private Set<StructureBuilder.Swap> kept = Collections.emptySet();

    public CPacketStructureBuild() {}

    public CPacketStructureBuild(BlockPos pos, int[] values, int upload, int flags, boolean[] demolishNodes, Set<StructureBuilder.Swap> kept, long preview) {
        this(pos, values, upload, flags, demolishNodes, kept);
        this.preview = preview;
    }

    public CPacketStructureBuild(BlockPos pos, int[] values, int upload, int flags, boolean[] demolishNodes, Set<StructureBuilder.Swap> kept) {
        this(pos, values, upload, flags, demolishNodes);
        this.kept = kept;
    }

    public CPacketStructureBuild(BlockPos pos, int[] values, int upload, int flags, boolean[] demolishNodes) {
        this(pos, values, upload, flags);
        this.demolishNodes = demolishNodes;
    }

    public CPacketStructureBuild(BlockPos pos, int[] values, int upload, int flags) {
        this.pos = pos;
        this.values = values;
        this.upload = upload;
        this.flags = flags;
    }

    @Override
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarIntArray(values);
        buf.writeVarInt(upload);
        buf.writeVarInt(flags);
        buf.writeVarInt(demolishNodes.length);
        for (boolean node : demolishNodes) buf.writeBoolean(node);
        StructureBuilder.Swap.write(buf, kept);
        if (preview != 0) buf.writeLong(preview);
    }

    @Override
    public void decode(FriendlyByteBuf buf) {
        pos = buf.readBlockPos();
        values = buf.readVarIntArray(StructureBuildUpload.MAX_VALUES);
        upload = buf.readVarInt();
        flags = buf.readVarInt() & StructureBuilder.ALL_FLAGS;
        int nodes = buf.readVarInt();
        if (nodes < 0 || nodes > StructureBuildUpload.MAX_VALUES) throw new IllegalArgumentException("Too many structure nodes: " + nodes);
        demolishNodes = new boolean[nodes];
        for (int i = 0; i < nodes; i++) demolishNodes[i] = buf.readBoolean();
        kept = StructureBuilder.Swap.read(buf);
        // 旧包没有预览指纹，只能确认没有待替换格子的方案（包括全部保留）。
        preview = buf.isReadable() ? buf.readLong() : 0;
    }

    @Override
    public void execute(IHandlerContext handler) {
        if (!(handler.getPlayer() instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()) return;
        var terminal = GTItems.TERMINAL.get();
        if (!player.getMainHandItem().is(terminal) && !player.getOffhandItem().is(terminal)) return;
        if (player.distanceToSqr(pos.getCenter()) > MAX_DISTANCE_SQR || !player.level().isLoaded(pos)) return;
        if (!(MetaMachine.getMachine(player.level(), pos) instanceof IMultiController controller)) return;
        var definition = controller.self().getDefinition();
        var structure = definition.displayStructure();
        var layout = structure == null ? null : structure.layout(values);
        var choices = layout == null ? null : StructureBuildUpload.take(player, upload, definition, values, layout.cells().size());
        if (choices == null) {
            player.sendSystemMessage(StructureBuilder.INVALID);
            return;
        }
        StructureBuilder.build(player, controller, layout, choices, flags, demolishNodes.length == 0 ? null : demolishNodes, kept, values, preview);
    }
}
