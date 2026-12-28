package com.gregtechceu.gtceu.api.pipenet;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * A shared predecessor graph for shortest paths with the same transport properties.
 * Add alternatives during breadth-first traversal only. Matching reads live cover settings.
 */
public final class RouteFilter<T> implements Predicate<T> {

    private static final ThreadLocal<Search<?>> SEARCH = ThreadLocal.withInitial(Search::new);
    private final RouteFilter<T> previous;
    private final Predicate<T> condition;
    private RouteFilter<T> alternative;

    public RouteFilter(@Nullable RouteFilter<T> previous, @Nullable Predicate<T> condition) {
        // 父层已完成汇合，跳过既无分叉也无过滤器的直管。
        this.previous = previous != null && previous.condition == null && previous.alternative == null ? previous.previous : previous;
        this.condition = condition;
    }

    public void addAlternative(RouteFilter<T> branch) {
        if (previous == null && condition == null) return;
        branch.alternative = alternative;
        alternative = branch;
    }

    public List<Predicate<T>> asFilters() {
        return previous == null && condition == null ? Collections.emptyList() : List.of(this);
    }

    @Override
    public boolean test(T stack) {
        for (var path = this; path != null; path = path.previous) {
            if (path.alternative != null) return matchesBranch(path, stack);
            if (path.condition != null && !path.condition.test(stack)) return false;
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static <T> boolean matchesBranch(RouteFilter<T> start, T stack) {
        // 仅汇合路径需要工作区。一次匹配只展开每个前驱一次，回调重入时不借用外层搜索状态。
        var search = (Search<T>) SEARCH.get();
        if (!search.visited.isEmpty()) search = new Search<>();
        try {
            search.pending.push(start);
            while (!search.pending.isEmpty()) {
                var path = search.pending.pop();
                if (!search.visited.add(path)) continue;
                for (var edge = path; edge != null; edge = edge.alternative) {
                    if (edge.condition != null && !edge.condition.test(stack)) continue;
                    if (edge.previous == null) return true;
                    search.pending.push(edge.previous);
                }
            }
            return false;
        } finally {
            search.pending.clear();
            search.visited.clear();
        }
    }

    private static final class Search<T> {

        final ArrayDeque<RouteFilter<T>> pending = new ArrayDeque<>();
        final ReferenceOpenHashSet<RouteFilter<T>> visited = new ReferenceOpenHashSet<>();
    }
}
