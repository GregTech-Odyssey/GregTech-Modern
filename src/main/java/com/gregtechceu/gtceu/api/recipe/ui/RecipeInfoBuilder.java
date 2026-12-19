package com.gregtechceu.gtceu.api.recipe.ui;

import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;

import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;

import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * 配方页信息区的收集器：配方条件、配方扩展、配方修饰器、配方类型的附加内容都往这里追加。
 * <p>
 * 信息区是一块只读的状态面板（uipro {@code StatusPanel}），每条信息一行；配方要求的额外物品/流体
 * （所需线圈、维度、邻接流体、研究数据等）以展示槽的形式排在状态面板下方；与信息关联的槽可排在面板内。
 * <p>
 * 同一套追加代码会跑两遍：一遍只数行数和槽数（算配方页尺寸，EMI 翻页排版时对整个类别的配方都要算一次），
 * 一遍才真正建控件。所以数值和槽位都以 {@link Supplier} 传入，只数数时不会被调用，建页后数值只取一次；
 * 追加与否只能取决于配方本身，两遍必须追加同样多的行和槽。
 */
public interface RecipeInfoBuilder {

    /**
     * 一行"名称 …… 数值"。{@code label} 是名称，数值单独给（不要用带 %s 的整句键）。
     */
    RecipeInfoBuilder line(Component label, Supplier<Component> value);

    default RecipeInfoBuilder requirement(Component label, Supplier<Component> value) {
        return line(label, value);
    }

    /** 一行整句（没有名称），用于不好拆成名称和数值的说明。 */
    RecipeInfoBuilder sentence(Supplier<Component> text);

    /** 一行整句（没有名称）。 */
    default RecipeInfoBuilder sentence(Component text) {
        return sentence(() -> text);
    }

    default RecipeInfoBuilder link(Supplier<Component> text, Runnable onClick) {
        return sentence(text);
    }

    default RecipeInfoBuilder detail(IGuiTexture icon, Supplier<Component> text, Supplier<Widget> slot) {
        return detail(icon, text, null, 1, i -> slot.get());
    }

    default RecipeInfoBuilder detailLink(IGuiTexture icon, Supplier<Component> text, Runnable onClick, Supplier<Widget> slot) {
        return detail(icon, text, onClick, 1, i -> slot.get());
    }

    /** 参数表下方的一行：左侧是图标和说明，右侧是与说明对应的展示槽。 */
    default RecipeInfoBuilder detail(IGuiTexture icon, Supplier<Component> text, @Nullable Runnable onClick,
                                     int slotCount, IntFunction<Widget> slots) {
        if (onClick == null) sentence(text);
        else link(text, onClick);
        for (int i = 0; i < slotCount; i++) {
            int index = i;
            slot(() -> slots.apply(index));
        }
        return this;
    }

    /**
     * 配方要求的额外展示槽（18 见方，只展示、不可取放），排在状态面板下方。
     * 控件应是 uipro {@code ItemSlot} / {@code FluidSlot}（或其他实现了 {@code IRecipeIngredientSlot} 的槽），
     * 这样在配方查看器里能按 EMI 的方式查配方、查用途。
     */
    RecipeInfoBuilder slot(Supplier<Widget> slot);

    /** 信息面板内的展示槽（18 见方），排在说明行下方，按面板可用宽度换行。 */
    default RecipeInfoBuilder panelSlot(Supplier<Widget> slot) {
        return slot(slot);
    }
}
