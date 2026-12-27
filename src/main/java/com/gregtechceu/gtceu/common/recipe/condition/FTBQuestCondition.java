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
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.quest.BaseQuestFile;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;

public class FTBQuestCondition extends RecipeCondition {

    private static final Component COMPLETED = Component.translatable("gtceu.recipe.info.quest");
    private static final Component NOT_COMPLETED = Component.translatable("gtceu.recipe.info.quest_not_completed");

    private final long parsedQuestId;

    public FTBQuestCondition(boolean isReverse, long questId) {
        super(isReverse);
        this.parsedQuestId = questId;
    }

    private Component questTitle() {
        var server = GTCEu.getMinecraftServer();
        BaseQuestFile file = null;
        if (server != null && server.isSameThread()) {
            file = FTBQuestsAPI.api().getQuestFile(false);
        } else if (GTCEu.isClientThread()) {
            file = FTBQuestsClient.getClientQuestFile();
        }
        var quest = file == null ? null : file.get(parsedQuestId);
        return quest == null ? Component.literal(QuestObjectBase.getCodeString(parsedQuestId)) : quest.getTitle();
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
        var team = ftbOwner.getTeam();
        if (team == null) return false;
        var file = FTBQuestsAPI.api().getQuestFile(false);
        var quest = file == null ? null : file.get(parsedQuestId);
        return quest != null && file.getOrCreateTeamData(team).isCompleted(quest);
    }
}
