package com.gregtechceu.gtceu.api.misc.virtualregistry;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public abstract class VirtualEntry implements INBTSerializable<CompoundTag> {

    public static final String DEFAULT_COLOR = "FFFFFFFF";
    protected static final String COLOR_KEY = "color";
    protected static final String DESC_KEY = "description";
    @NotNull
    private String description = "";
    @Getter
    private int color = -1;
    @Getter
    private String colorStr = DEFAULT_COLOR;
    // 仅统计已加载的服务端覆盖板，停机不解除绑定。读档后由覆盖板重新登记。
    private int linkedCovers;

    public abstract EntryTypes<? extends VirtualEntry> getType();

    public void setColor(String color) {
        this.color = parseColor(color);
        this.colorStr = color.toUpperCase(Locale.ROOT);
    }

    public void setColor(int color) {
        this.color = color;
        this.colorStr = Integer.toHexString(color).toUpperCase(Locale.ROOT);
    }

    public static int parseColor(String colorString) {
        if (colorString.length() < 8) {
            throw new IllegalArgumentException("Invalid color string: " + colorString);
        }
        int red = Integer.parseInt(colorString.substring(0, 2), 16);
        int green = Integer.parseInt(colorString.substring(2, 4), 16);
        int blue = Integer.parseInt(colorString.substring(4, 6), 16);
        int alpha = Integer.parseInt(colorString.substring(6, 8), 16);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof VirtualEntry other)) return false;
        return this.getType() == other.getType() && this.color == other.color && this.description.equals(other.description);
    }

    @Override
    public CompoundTag serializeNBT() {
        var tag = new CompoundTag();
        tag.putString(COLOR_KEY, this.colorStr);
        if (!description.isEmpty()) tag.putString(DESC_KEY, this.description);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        setColor(nbt.getString(COLOR_KEY));
        if (nbt.contains(DESC_KEY)) this.description = nbt.getString(DESC_KEY);
    }

    /** Registers one loaded server cover, including a cover with transfers disabled. */
    public void linkCover() {
        linkedCovers++;
    }

    /** Releases one matching server-side registration before checking whether the channel can be removed. */
    public void unlinkCover() {
        linkedCovers--;
    }

    public boolean canRemove() {
        return linkedCovers == 0 && description.isEmpty();
    }

    @NotNull
    public String getDescription() {
        return this.description;
    }

    /**
     * @return {@code this}.
     */
    public VirtualEntry setDescription(@NotNull final String description) {
        if (description == null) {
            throw new NullPointerException("description is marked non-null but is null");
        }
        this.description = description;
        return this;
    }
}
