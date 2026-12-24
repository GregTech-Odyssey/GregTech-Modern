package com.gregtechceu.gtceu.api.machine.multiblockpro.connection;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.pattern.Predicates;

import com.lowdragmc.lowdraglib.utils.BlockInfo;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

public final class StructureConnection {

    private final ResourceLocation id;
    private final String translationKey;
    private final CopyOnWriteArrayList<MachineDefinition> members = new CopyOnWriteArrayList<>();
    private final List<MachineDefinition> memberView = Collections.unmodifiableList(members);
    private final CopyOnWriteArrayList<MultiblockMachineDefinition> hosts = new CopyOnWriteArrayList<>();
    private final List<MultiblockMachineDefinition> hostView = Collections.unmodifiableList(hosts);
    @Nullable
    private final Supplier<StructureCellPredicate> vacant;
    private volatile StructureCellPredicate cell;

    private StructureConnection(ResourceLocation id, String translationKey, @Nullable Supplier<StructureCellPredicate> vacant) {
        this.id = id;
        this.translationKey = translationKey;
        this.vacant = vacant;
    }

    public static StructureConnection parentChild(ResourceLocation id, String translationKey) {
        return new StructureConnection(id, translationKey, null);
    }

    public static StructureConnection parentChild(ResourceLocation id, String translationKey, Supplier<StructureCellPredicate> vacant) {
        return new StructureConnection(id, translationKey, vacant);
    }

    public ResourceLocation getId() {
        return id;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public Component getName() {
        return Component.translatable(translationKey);
    }

    public List<MachineDefinition> getMembers() {
        return memberView;
    }

    public List<MultiblockMachineDefinition> getHosts() {
        return hostView;
    }

    public void addHost(MultiblockMachineDefinition definition) {
        hosts.addIfAbsent(definition);
    }

    public boolean accepts(MachineDefinition definition) {
        return members.contains(definition);
    }

    public void mount(MachineDefinition definition) {
        members.addIfAbsent(definition);
    }

    public StructureCellPredicate cell() {
        var predicate = cell;
        if (predicate == null) {
            synchronized (this) {
                predicate = cell;
                if (predicate == null) {
                    var machines = new StructureCellPredicate(state -> isMember(state.getBlockState().getBlock()), () -> BlockInfo.fromBlock(Blocks.BARRIER),
                            this::blocks).setPreviewCount(0);
                    var empty = vacant != null ? vacant.get() : Predicates.blocks(Blocks.BARRIER).or(Predicates.air().setPreviewCount(0));
                    cell = predicate = empty.or(machines);
                }
            }
        }
        return predicate;
    }

    private boolean isMember(Block block) {
        for (var member : members) {
            if (member.get() == block) return true;
        }
        return false;
    }

    private Block[] blocks() {
        var blocks = new Block[members.size()];
        for (int i = 0; i < blocks.length; i++) blocks[i] = members.get(i).get();
        return blocks;
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
