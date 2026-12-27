package com.gregtechceu.gtceu.uiwidgets.patternbuilder;

import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuildSupply;
import com.gregtechceu.gtceu.common.network.GTNetwork;
import com.gregtechceu.gtceu.common.network.packets.CPacketCarriedStock;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;

import java.util.Collection;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class CarriedStock {

    private static Reference2LongOpenHashMap<Item> counts = new Reference2LongOpenHashMap<>();
    private static int version;

    private CarriedStock() {}

    public static boolean request() {
        return request(false, List.of());
    }

    public static boolean request(boolean network, Collection<Item> wanted) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        counts = StructureBuildSupply.of(player, false).count();
        version++;
        GTNetwork.NETWORK.sendToServer(new CPacketCarriedStock(network, wanted));
        return true;
    }

    public static long get(Item item) {
        return counts.getLong(item);
    }

    public static int version() {
        return version;
    }

    public static void accept(Reference2LongOpenHashMap<Item> received) {
        counts = received;
        version++;
    }

    public static void clear() {
        counts = new Reference2LongOpenHashMap<>();
        version++;
    }
}
