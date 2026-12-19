package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipeDefinition;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.handler.IRecipeHandlerHolder;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.api.recipe.ui.RecipeInfoBuilder;
import com.gregtechceu.gtceu.common.machine.owner.FTBOwner;
import com.gregtechceu.gtceu.common.machine.owner.MachineOwner;

import net.minecraft.network.chat.Component;

import dev.ftb.mods.ftbquests.api.FTBQuestsAPI;
import dev.ftb.mods.ftbquests.quest.BaseQuestFile;
import dev.ftb.mods.ftbquests.quest.QuestObject;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

public class FTBQuestCondition extends RecipeCondition {

    private static final Component COMPLETED = Component.translatable("gtceu.recipe.info.quest");
    private static final Component NOT_COMPLETED = Component.translatable("gtceu.recipe.info.quest_not_completed");

    private static final Long2ObjectOpenHashMap<QuestObject> QUEST_CACHE = new Long2ObjectOpenHashMap<>();
    private static BaseQuestFile cachedQuestFile;
    private final long parsedQuestId;

    public FTBQuestCondition(boolean isReverse, long questId) {
        super(isReverse);
        this.parsedQuestId = questId;
    }

    public static void clearCache() {
        cachedQuestFile = null;
        QUEST_CACHE.clear();
    }

    private Component questTitle() {
        var file = FTBQuestsAPI.api().getQuestFile(GTCEu.isClientThread());
        var quest = file == null ? null : file.get(parsedQuestId);
        return quest == null ? Component.literal(Long.toHexString(parsedQuestId)) : quest.getTitle();
    }

    private QuestObject getQuest(BaseQuestFile questFile) {
        if (cachedQuestFile != questFile) {
            cachedQuestFile = questFile;
            QUEST_CACHE.clear();
        }
        return QUEST_CACHE.computeIfAbsent(parsedQuestId, questFile::get);
    }

    @Override
    public Component getTooltips() {
        Component questTitle = questTitle();
        if (isReverse) {
            return Component.translatable("recipe.condition.quest.not_completed.tooltip", questTitle);
        } else {
            return Component.translatable("recipe.condition.quest.completed.tooltip", questTitle);
        }
    }

    @Override
    public void appendInfo(GTRecipeDefinition recipe, RecipeInfoBuilder info) {
        info.requirement(isReverse ? NOT_COMPLETED : COMPLETED, this::questTitle);
    }

    @Override
    public boolean testCondition(IRecipeHandlerHolder holder, RecipeHandlerUnit unit, GTRecipeDefinition recipe) {
        MachineOwner owner = holder.self().getOwner();
        if (!(owner instanceof FTBOwner ftbOwner)) return false;
        if (ftbOwner.getTeam() == null) return false;
        BaseQuestFile questFile = FTBQuestsAPI.api().getQuestFile(false);
        return questFile.getOrCreateTeamData(ftbOwner.getTeam()).isCompleted(getQuest(questFile));
    }
}
