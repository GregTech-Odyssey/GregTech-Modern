package com.gregtechceu.gtceu.api.machine.feature.multiblock;

import com.gregtechceu.gtceu.api.capability.IParallelHatch;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.handler.IRecipeHandler;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;

import net.minecraft.server.level.ServerLevel;

import com.suried.gtoutils.schedule.SchedulerRegistry;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public interface IWorkableMultiController extends IMultiController, IRecipeLogicMachine {

    /**
     * The instance of {@link IParallelHatch} attached to this Controller.
     * <p>
     * Note that this will return a singular instance, and will not account for multiple attached IParallelHatches
     */
    @Nullable
    IParallelHatch getParallelHatch();

    @NotNull
    @Override
    default GTRecipeType[] getAvailableRecipeTypes() {
        var cache = getAvailableRecipeTypesCache();
        if (cache == null) {
            cache = getRecipeTypes();
            var list = new ArrayList<GTRecipeType>(cache.length);
            for (var type : cache) {
                if (recipeTypeAvailable(type)) list.add(type);
            }
            cache = list.toArray(new GTRecipeType[0]);
            setAvailableRecipeTypesCache(cache);
            for (var p : getParts()) {
                if (p instanceof IWorkableMultiPart part) {
                    part.setAvailableRecipeTypes(cache);
                }
            }
        }
        return cache;
    }

    /**
     *
     * @return Whether batching is enabled on this multiblock
     */
    default boolean isBatchEnabled() {
        return false;
    }

    default boolean hasBatchConfig() {
        return true;
    }

    @Override
    default List<RecipeHandlerUnit> getOutputUnits(GTRecipe recipe) {
        if (recipe.outputColor != -1) {
            var unit = getOutputColorMap().get(recipe.outputColor);
            if (unit != null) {
                return Collections.singletonList(unit);
            }
        }
        return getOutputUnits();
    }

    void refreshPartHandlers(IWorkableMultiPart part);

    default void arrangeHandlerList() {
        if (self().getLevel() instanceof ServerLevel serverLevel) {
            getRecipeLogic().markLastRecipeDirty();
            SchedulerRegistry.of(serverLevel).schedule(getRecipeLogic()::updateTickSubscription);
        }
        getOutputColorMap().clear();
        var outputs = getCapabilitiesProxy(IO.OUT);
        if (outputs.isEmpty()) {
            setOutputUnits(Collections.emptyList());
        } else {
            for (var unit : outputs) {
                if (unit.part != null) unit.refreshPriority();
            }
            outputs.sort(RecipeHandlerUnit.TYPE_COMPARATOR);
            Int2ObjectOpenHashMap<List<RecipeHandlerUnit>> colour = new Int2ObjectOpenHashMap<>();
            List<RecipeHandlerUnit> untreated = new ArrayList<>();
            List<RecipeHandlerUnit> distinct = new ArrayList<>();
            for (var handler : RecipeHandlerUnit.filterContent(outputs)) {
                if (handler.part != null) {
                    var color = handler.part.self().getPaintingColor();
                    if (color != -1) {
                        colour.computeIfAbsent(color, k -> new ArrayList<>()).add(handler);
                        continue;
                    }
                }
                untreated.add(handler);
            }
            colour.int2ObjectEntrySet().fastForEach(e -> {
                var handlers = new ReferenceOpenHashSet<IRecipeHandler>();
                for (var list : e.getValue()) {
                    handlers.addAll(Arrays.asList(list.allHandlers));
                }
                var wrapper = e.getValue().getFirst().wrapper(handlers);
                var color = e.getIntKey();
                wrapper.setColor(color);
                distinct.add(wrapper);
                getOutputColorMap().put(color, wrapper);
            });
            if (!untreated.isEmpty()) {
                var handlers = new ReferenceOpenHashSet<IRecipeHandler>();
                for (var list : untreated) {
                    handlers.addAll(Arrays.asList(list.allHandlers));
                }
                var wrapper = untreated.getFirst().wrapper(handlers);
                distinct.add(wrapper);
            }
            distinct.sort(RecipeHandlerUnit.PRIORITY_COMPARATOR);
            setOutputUnits(distinct);
        }
        var inputs = getCapabilitiesProxy(IO.IN);
        if (inputs.isEmpty()) {
            setInputUnits(Collections.emptyList());
        } else {
            for (var unit : inputs) {
                if (unit.part != null) unit.refreshPriority();
            }
            inputs.sort(RecipeHandlerUnit.TYPE_COMPARATOR);
            Int2ObjectOpenHashMap<Map<IMultiPart, List<RecipeHandlerUnit>>> colour = new Int2ObjectOpenHashMap<>();
            List<RecipeHandlerUnit> untreated = new ArrayList<>();
            List<RecipeHandlerUnit> distinct = new ArrayList<>();
            for (var handler : RecipeHandlerUnit.filterContent(inputs)) {
                if (handler.part != null) {
                    var color = handler.part.self().getPaintingColor();
                    if (color != -1) {
                        colour.computeIfAbsent(color, k -> new Reference2ReferenceLinkedOpenHashMap<>()).computeIfAbsent(handler.part, k -> new ArrayList<>()).add(handler);
                        continue;
                    }
                }
                untreated.add(handler);
            }
            colour.int2ObjectEntrySet().fastForEach(e -> {
                var map = e.getValue();
                var color = e.getIntKey();
                var same = new ArrayList<>(map.values());
                same.sort(Comparator.comparingInt(l -> -l.size()));
                var first = same.getFirst();
                for (int i = first.size() - 1; i >= 0; i--) {
                    var handlers = new ReferenceOpenHashSet<IRecipeHandler>();
                    for (var other : same) {
                        var otherList = other.get(Math.min(other.size() - 1, i));
                        handlers.addAll(Arrays.asList(otherList.allHandlers));
                    }
                    var wrapper = first.get(i).wrapper(handlers);
                    wrapper.setColor(color);
                    distinct.add(wrapper);
                }
            });
            if (!untreated.isEmpty()) {
                var it = untreated.iterator();
                while (it.hasNext()) {
                    var handler = it.next();
                    if (handler.isDistinct) {
                        distinct.add(handler);
                        it.remove();
                    }
                }
                if (!untreated.isEmpty()) {
                    var handlers = new ReferenceOpenHashSet<IRecipeHandler>();
                    for (var handler : untreated) {
                        handlers.addAll(Arrays.asList(handler.allHandlers));
                    }
                    var wrapper = untreated.getFirst().wrapper(handlers);
                    distinct.add(wrapper);
                }
            }
            distinct.sort(RecipeHandlerUnit.PRIORITY_COMPARATOR);
            setInputUnits(distinct);
        }
    }

    Int2ReferenceOpenHashMap<RecipeHandlerUnit> getOutputColorMap();

    void setInputUnits(List<RecipeHandlerUnit> handlers);

    void setOutputUnits(List<RecipeHandlerUnit> handlers);

    IWorkableMultiPart[] getOnWorkingPart();

    IWorkableMultiPart[] getBeforeWorkingPart();

    IWorkableMultiPart[] getAfterWorkingPart();

    IWorkableMultiPart[] getModifyRecipePart();
}
