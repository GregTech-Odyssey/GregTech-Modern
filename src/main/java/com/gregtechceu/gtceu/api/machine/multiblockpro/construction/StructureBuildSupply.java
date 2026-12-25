package com.gregtechceu.gtceu.api.machine.multiblockpro.construction;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.item.LampBlockItem;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraftforge.items.wrapper.PlayerOffhandInvWrapper;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.menu.locator.MenuLocators;
import de.mari_023.ae2wtlib.curio.CurioLocator;
import de.mari_023.ae2wtlib.terminal.IUniversalWirelessTerminalItem;
import de.mari_023.ae2wtlib.wct.CraftingTerminalHandler;
import de.mari_023.ae2wtlib.wut.WUTHandler;
import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import me.kall.duplicationless.ext.RegistryEntry;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;

public final class StructureBuildSupply {

    private static final String BACKPACK_MOD = "sophisticatedbackpacks";
    private static final int BUCKET_VOLUME = 1000;

    public enum FluidTake {
        NONE,
        BUCKET,
        STORED
    }

    private final Player player;
    private final List<IItemHandler> handlers;
    private final Reference2ObjectOpenHashMap<Item, int[]> cursors = new Reference2ObjectOpenHashMap<>();
    @Nullable
    private final IStorageService network;
    @Nullable
    private final IActionSource source;

    private StructureBuildSupply(Player player, List<IItemHandler> handlers, @Nullable IStorageService network, @Nullable IActionSource source) {
        this.player = player;
        this.handlers = handlers;
        this.network = network;
        this.source = source;
    }

    public static StructureBuildSupply of(Player player, boolean backpacks) {
        return new StructureBuildSupply(player, handlers(player, backpacks), null, null);
    }

    public static StructureBuildSupply of(ServerPlayer player, boolean backpacks, boolean network) {
        var storage = network ? Network.storage(player) : null;
        return new StructureBuildSupply(player, handlers(player, backpacks), storage, storage == null ? null : IActionSource.ofPlayer(player));
    }

    public static boolean hasNetwork(ServerPlayer player) {
        return Network.storage(player) != null;
    }

    public boolean usesNetwork() {
        return network != null;
    }

    private static List<IItemHandler> handlers(Player player, boolean backpacks) {
        var handlers = new ArrayList<IItemHandler>();
        var main = new PlayerMainInvWrapper(player.getInventory());
        var offhand = new PlayerOffhandInvWrapper(player.getInventory());
        handlers.add(main);
        handlers.add(offhand);
        if (backpacks) {
            var containers = new ArrayList<IItemHandler>();
            containers.add(main);
            containers.add(offhand);
            if (GTCEu.Mods.isCuriosLoaded()) Curios.equipped(player, containers);
            for (var container : containers) {
                for (int slot = 0; slot < container.getSlots(); slot++) {
                    var stack = container.getStackInSlot(slot);
                    if (isBackpack(stack)) stack.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handlers::add);
                }
            }
        }
        return handlers;
    }

    private static boolean isBackpack(ItemStack stack) {
        return !stack.isEmpty() && BACKPACK_MOD.equals(RegistryEntry.get(stack.getItem()).getNamespace());
    }

    private static boolean usable(ItemStack stack) {
        return !stack.isEmpty() && (!stack.hasTag() || stack.getItem() instanceof LampBlockItem);
    }

    public Reference2LongOpenHashMap<Item> count() {
        var counts = new Reference2LongOpenHashMap<Item>();
        for (var handler : handlers) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                var stack = handler.getStackInSlot(slot);
                if (usable(stack)) counts.addTo(stack.getItem(), stack.getCount());
                else if (!stack.isEmpty()) countFluids(stack, counts);
            }
        }
        return counts;
    }

    private static void countFluids(ItemStack stack, Reference2LongOpenHashMap<Item> counts) {
        var fluids = stack.copyWithCount(1).getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElse(null);
        if (fluids == null) return;
        for (int tank = 0; tank < fluids.getTanks(); tank++) {
            var fluid = fluids.getFluidInTank(tank);
            if (fluid.isEmpty() || fluid.hasTag()) continue;
            var bucket = fluid.getFluid().getBucket();
            long buckets = fluid.getAmount() / BUCKET_VOLUME;
            if (bucket != Items.AIR && buckets > 0) counts.addTo(bucket, buckets * stack.getCount());
        }
    }

    public void countNetwork(Reference2LongOpenHashMap<Item> counts, Iterable<Item> wanted) {
        if (network == null) return;
        var available = network.getCachedInventory();
        if (available.isEmpty()) return;
        for (var item : wanted) {
            long amount = item instanceof LampBlockItem ? countLampNetwork(available, item) : available.get(AEItemKey.of(item));
            if (amount > 0) counts.addTo(item, amount);
            if (item instanceof BucketItem bucket && bucket.getFluid() != Fluids.EMPTY) {
                long buckets = available.get(AEFluidKey.of(bucket.getFluid())) / BUCKET_VOLUME;
                if (buckets > 0) counts.addTo(item, buckets);
            }
        }
    }

    private static long countLampNetwork(KeyCounter available, Item item) {
        long amount = 0;
        for (var it = available.findFuzzyValue(AEItemKey.of(item), FuzzyMode.IGNORE_ALL).iterator(); it.hasNext();) {
            long count = it.nextLong();
            if (count > 0) amount += count;
        }
        return amount;
    }

    public void giveBack(Player player, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (network != null && usable(stack)) {
            long inserted = network.getInventory().insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, source);
            stack.shrink((int) inserted);
            if (stack.isEmpty()) return;
        }
        if (!player.addItem(stack)) player.drop(stack, false);
    }

    public ItemStack take(Item item) {
        var taken = takeCarried(item);
        if (!taken.isEmpty() || network == null) return taken;
        var inventory = network.getInventory();
        if (item instanceof LampBlockItem) {
            var available = network.getCachedInventory();
            if (available.isEmpty()) return ItemStack.EMPTY;
            for (var key : available.findFuzzyKey(AEItemKey.of(item), FuzzyMode.IGNORE_ALL)) {
                if (key instanceof AEItemKey itemKey && inventory.extract(itemKey, 1, Actionable.MODULATE, source) > 0) {
                    return itemKey.toStack(1);
                }
            }
            return ItemStack.EMPTY;
        }
        return inventory.extract(AEItemKey.of(item), 1, Actionable.MODULATE, source) > 0 ? new ItemStack(item) : ItemStack.EMPTY;
    }

    public FluidTake takeFluid(Fluid fluid) {
        if (!takeCarried(fluid.getBucket()).isEmpty()) return FluidTake.BUCKET;
        if (drainCarried(fluid) || drainNetwork(fluid)) return FluidTake.STORED;
        return FluidTake.NONE;
    }

    private boolean drainCarried(Fluid fluid) {
        var wanted = new FluidStack(fluid, BUCKET_VOLUME);
        for (var handler : handlers) {
            if (!(handler instanceof IItemHandlerModifiable modifiable)) continue;
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                var stack = handler.getStackInSlot(slot);
                if (stack.isEmpty() || usable(stack)) continue;
                var one = stack.copyWithCount(1);
                var fluids = one.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElse(null);
                if (fluids == null || fluids.drain(wanted, IFluidHandler.FluidAction.SIMULATE).getAmount() < BUCKET_VOLUME) continue;
                if (fluids.drain(wanted, IFluidHandler.FluidAction.EXECUTE).getAmount() < BUCKET_VOLUME) continue;
                writeBack(modifiable, slot, stack, fluids);
                return true;
            }
        }
        return false;
    }

    private void writeBack(IItemHandlerModifiable handler, int slot, ItemStack stack, IFluidHandlerItem fluids) {
        var container = fluids.getContainer();
        if (stack.getCount() == 1) {
            if (!ItemStack.matches(stack, container)) handler.setStackInSlot(slot, container);
            return;
        }
        handler.setStackInSlot(slot, stack.copyWithCount(stack.getCount() - 1));
        if (!container.isEmpty()) player.getInventory().placeItemBackInInventory(container);
    }

    private boolean drainNetwork(Fluid fluid) {
        if (network == null) return false;
        var key = AEFluidKey.of(fluid);
        var inventory = network.getInventory();
        if (inventory.extract(key, BUCKET_VOLUME, Actionable.SIMULATE, source) < BUCKET_VOLUME) return false;
        long drained = inventory.extract(key, BUCKET_VOLUME, Actionable.MODULATE, source);
        if (drained >= BUCKET_VOLUME) return true;
        if (drained > 0) inventory.insert(key, drained, Actionable.MODULATE, source);
        return false;
    }

    private ItemStack takeCarried(Item item) {
        var cursor = cursors.computeIfAbsent(item, k -> new int[2]);
        for (int h = cursor[0]; h < handlers.size(); h++) {
            var handler = handlers.get(h);
            for (int slot = h == cursor[0] ? cursor[1] : 0; slot < handler.getSlots(); slot++) {
                var stack = handler.getStackInSlot(slot);
                if (!usable(stack) || !stack.is(item)) continue;
                var taken = handler.extractItem(slot, 1, false);
                if (taken.isEmpty()) continue;
                cursor[0] = h;
                cursor[1] = slot;
                return taken;
            }
        }
        cursor[0] = handlers.size();
        return ItemStack.EMPTY;
    }

    private static final class Network {

        @Nullable
        private static IStorageService storage(ServerPlayer player) {
            if (!GTCEu.isModLoaded(GTValues.MODID_AE2WTLIB)) return null;
            return Wireless.storage(player);
        }
    }

    private static final class Wireless {

        @Nullable
        private static IStorageService storage(ServerPlayer player) {
            var handler = CraftingTerminalHandler.getCraftingTerminalHandler(player);
            var grid = handler.getLocator() == null ? null : handler.getTargetGrid();
            if (grid == null) grid = anyTerminal(player);
            return grid == null ? null : grid.getStorageService();
        }

        @Nullable
        private static IGrid anyTerminal(ServerPlayer player) {
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                if (!linked(player, inventory.getItem(slot))) continue;
                var grid = grid(MenuLocators.forInventorySlot(slot).locate(player, WirelessTerminalMenuHost.class));
                if (grid != null) return grid;
            }
            return GTCEu.Mods.isCuriosLoaded() ? CurioTerminals.grid(player) : null;
        }

        private static boolean linked(ServerPlayer player, ItemStack stack) {
            return stack.getItem() instanceof WirelessTerminalItem terminal && terminal.getLinkedGrid(stack, player.level(), null) != null;
        }

        @Nullable
        private static IGrid grid(@Nullable WirelessTerminalMenuHost host) {
            var node = host == null ? null : host.getActionableNode();
            return node == null ? null : node.getGrid();
        }
    }

    private static final class CurioTerminals {

        @Nullable
        private static IGrid grid(ServerPlayer player) {
            var curios = CuriosApi.getCuriosInventory(player).resolve().orElse(null);
            if (curios == null) return null;
            for (var result : curios.findCurios(stack -> Wireless.linked(player, stack))) {
                var stack = result.stack();
                var host = stack.getItem() instanceof IUniversalWirelessTerminalItem && !WUTHandler.getCurrentTerminal(stack).isEmpty() ?
                        new CurioLocator(result.slotContext()).locate(player, WirelessTerminalMenuHost.class) :
                        new WirelessTerminalMenuHost(player, null, stack, (p, menu) -> {});
                var grid = Wireless.grid(host);
                if (grid != null) return grid;
            }
            return null;
        }
    }

    private static final class Curios {

        private static void equipped(Player player, List<IItemHandler> containers) {
            CuriosApi.getCuriosInventory(player).ifPresent(curios -> containers.add(curios.getEquippedCurios()));
        }
    }
}
