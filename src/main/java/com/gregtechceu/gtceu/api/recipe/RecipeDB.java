package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;

import com.gto.recipesearch.*;

import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class RecipeDB extends AbstractRecipeDB<GTRecipeDefinition> {

    private SearchContext searchContext = new SearchContext();

    public RecipeDB() {
        super();
    }

    void clearSearchContext() {
        searchContext = new SearchContext();
    }

    // 匹配回调可能在同一配方库再次检索。每层独立保留遍历位置和匹配状态，按实际嵌套深度复用。
    private SearchContext acquireContext() {
        var ctx = searchContext;
        while (ctx.unitMatcher.canHandle != null || ctx.mapMatcher.canHandle != null) {
            if (ctx.nested == null) ctx.nested = new SearchContext();
            ctx = ctx.nested;
        }
        return ctx;
    }

    public boolean search(RecipeHandlerUnit unit, IntLongMap map, BiPredicate<RecipeHandlerUnit, GTRecipeDefinition> canHandle) {
        if (unit != null && unit.isSearchEmpty(this, map)) return false;
        boolean matchedAny = false;
        if (rootBranch != null) {
            var ctx = acquireContext();
            var matcher = ctx.unitMatcher;
            matcher.unit = unit;
            matcher.map = map;
            matcher.canHandle = canHandle;
            matcher.matchedAny = false;
            try {
                ctx.searcher.reset(maxSearchDepth, rootBranch, map, unit != null ? unit.searchKeys(map) : map.toIntArray(), matcher, null);
                if (ctx.searcher.findAny() != null) return true;
                matchedAny = matcher.matchedAny;
            } finally {
                matcher.unit = null;
                matcher.map = null;
                matcher.canHandle = null;
            }
        }
        if (!unindexedSerial.isEmpty()) {
            for (var recipe : unindexedSerial) {
                if (canHandle.test(unit, recipe)) return true;
            }
            return false;
        }
        // 仅在无未索引配方且没有任何配方通过原料初筛时缓存空结果，避免把缺电/输出满/外部条件失败误缓存
        if (!matchedAny && unit != null) unit.markSearchEmpty(this, map);
        return false;
    }

    public boolean search(IntLongMap map, Predicate<GTRecipeDefinition> canHandle) {
        if (rootBranch != null) {
            var ctx = acquireContext();
            var matcher = ctx.mapMatcher;
            matcher.map = map;
            matcher.canHandle = canHandle;
            try {
                ctx.searcher.reset(maxSearchDepth, rootBranch, map, map.toIntArray(), matcher, null);
                if (ctx.searcher.findAny() != null) return true;
            } finally {
                matcher.map = null;
                matcher.canHandle = null;
            }
        }
        if (!unindexedSerial.isEmpty()) {
            for (var recipe : unindexedSerial) {
                if (canHandle.test(recipe)) return true;
            }
        }
        return false;
    }

    @Override
    protected boolean supportsParallel(GTRecipeDefinition recipe) {
        return false;
    }

    @Override
    protected IntLongMap extractIngredientMap(GTRecipeDefinition recipe) {
        var intMap = new IntLongMap();
        var items = recipe.itemInputs;
        for (int i = 0; i < items.size(); i++) recipe.recipeType.convertIngredient(items.ingredient(i), items.amount(i), intMap);
        var fluids = recipe.fluidInputs;
        for (int i = 0; i < fluids.size(); i++) recipe.recipeType.convertIngredient(fluids.ingredient(i), fluids.amount(i), intMap);
        for (var extension : recipe.recipeExtensions) {
            extension.extractInput(recipe, intMap);
        }
        for (var extension : recipe.tickRecipeExtensions) {
            extension.extractInput(recipe, intMap);
        }
        return intMap;
    }

    @Override
    protected void setIngredientTable(GTRecipeDefinition gtRecipe, IngredientTable intMapContainer) {
        gtRecipe.container = intMapContainer;
    }

    @Override
    protected void finishBuild() {
        super.finishBuild();
        if (unindexedSerial.isEmpty()) return;
        GTCEu.LOGGER.warn("Unindexed: {}", unindexedSerial);
    }

    private static final class SearchContext {

        final RecipeSearcher<GTRecipeDefinition> searcher = new RecipeSearcher<>();
        final UnitMatcher unitMatcher = new UnitMatcher();
        final MapMatcher mapMatcher = new MapMatcher();
        SearchContext nested;
    }

    private static final class UnitMatcher implements Predicate<GTRecipeDefinition> {

        RecipeHandlerUnit unit;
        IntLongMap map;
        BiPredicate<RecipeHandlerUnit, GTRecipeDefinition> canHandle;
        boolean matchedAny;

        @Override
        public boolean test(GTRecipeDefinition r) {
            if (!r.container.match(map)) return false;
            matchedAny = true;
            return canHandle.test(unit, r);
        }
    }

    private static final class MapMatcher implements Predicate<GTRecipeDefinition> {

        IntLongMap map;
        Predicate<GTRecipeDefinition> canHandle;

        @Override
        public boolean test(GTRecipeDefinition r) {
            return r.container.match(map) && canHandle.test(r);
        }
    }
}
