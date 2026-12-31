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
        var colorMap = getOutputColorMap();
        if (recipe.outputColor != -1) {
            var unit = colorMap.get(recipe.outputColor);
            if (unit != null) {
                return Collections.singletonList(unit);
            }
        }
        var uncolored = colorMap.get(-1);
        if (uncolored != null) {
            return Collections.singletonList(uncolored);
        }
        // 兼容旧版主仓 Mixin 未将无色输出组写入 outputColorMap(-1) 的情况
        for (var unit : getOutputUnits()) {
            if (unit.color == -1) {
                return Collections.singletonList(unit);
            }
        }
        return Collections.emptyList();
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
                getOutputColorMap().put(-1, wrapper);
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
                var sharedHandlers = new ReferenceOpenHashSet<IRecipeHandler>();
                var specialUnits = new ArrayList<RecipeHandlerUnit>();
                RecipeHandlerUnit firstShared = null;
                for (var partUnits : map.values()) {
                    if (partUnits.size() == 1) {
                        var unit = partUnits.getFirst();
                        if (unit.isDistinct) {
                            unit.setColor(color);
                            distinct.add(unit);
                            continue;
                        }
                        if (unit.getClass() == RecipeHandlerUnit.class) {
                            if (firstShared == null) firstShared = unit;
                            sharedHandlers.addAll(Arrays.asList(unit.allHandlers));
                            continue;
                        }
                    }
                    specialUnits.addAll(partUnits);
                }
                if (!specialUnits.isEmpty()) {
                    for (var unit : specialUnits) {
                        if (sharedHandlers.isEmpty()) {
                            unit.setColor(color);
                            distinct.add(unit);
                        } else {
                            var handlers = new ReferenceOpenHashSet<IRecipeHandler>(unit.allHandlers.length + sharedHandlers.size());
                            handlers.addAll(Arrays.asList(unit.allHandlers));
                            handlers.addAll(sharedHandlers);
                            var wrapper = unit.wrapper(handlers);
                            wrapper.setColor(color);
                            distinct.add(wrapper);
                        }
                    }
                } else if (firstShared != null) {
                    var wrapper = firstShared.wrapper(sharedHandlers);
                    wrapper.setColor(color);
                    distinct.add(wrapper);
                }
            });
            if (!untreated.isEmpty()) {
                var sharedHandlers = new ReferenceOpenHashSet<IRecipeHandler>();
                var specialUnits = new ArrayList<RecipeHandlerUnit>();
                RecipeHandlerUnit firstShared = null;
                for (var handler : untreated) {
                    if (handler.isDistinct) {
                        handler.setColor(-1);
                        distinct.add(handler);
                    } else if (handler.getClass() == RecipeHandlerUnit.class) {
                        if (firstShared == null) firstShared = handler;
                        sharedHandlers.addAll(Arrays.asList(handler.allHandlers));
                    } else {
                        specialUnits.add(handler);
                    }
                }
                if (!specialUnits.isEmpty()) {
                    for (var unit : specialUnits) {
                        if (sharedHandlers.isEmpty()) {
                            unit.setColor(-1);
                            distinct.add(unit);
                        } else {
                            var handlers = new ReferenceOpenHashSet<IRecipeHandler>(unit.allHandlers.length + sharedHandlers.size());
                            handlers.addAll(Arrays.asList(unit.allHandlers));
                            handlers.addAll(sharedHandlers);
                            var wrapper = unit.wrapper(handlers);
                            wrapper.setColor(-1);
                            distinct.add(wrapper);
                        }
                    }
                } else if (firstShared != null) {
                    var wrapper = firstShared.wrapper(sharedHandlers);
                    wrapper.setColor(-1);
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
