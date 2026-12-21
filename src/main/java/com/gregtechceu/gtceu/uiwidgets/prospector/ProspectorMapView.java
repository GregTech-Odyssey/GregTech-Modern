package com.gregtechceu.gtceu.uiwidgets.prospector;

import com.gregtechceu.gtceu.api.gui.misc.PacketProspecting;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.gui.texture.ProspectingTexture;
import com.gregtechceu.gtceu.api.item.IComponentItem;
import com.gregtechceu.gtceu.common.item.ProspectorScannerBehavior;
import com.gregtechceu.gtceu.integration.map.WaypointManager;
import com.gregtechceu.gtceu.integration.map.cache.client.GTClientCache;
import com.gregtechceu.gtceu.integration.map.cache.server.ServerCache;
import com.gregtechceu.gtceu.integration.map.layer.builtin.OreRenderLayer;
import com.gregtechceu.gtceu.integration.map.team.TeamProspectingService;
import com.gregtechceu.gtceu.uipro.Level;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.canvas.CanvasItem;
import com.gregtechceu.gtceu.uipro.canvas.CanvasLayer;
import com.gregtechceu.gtceu.uipro.canvas.CanvasPainter;
import com.gregtechceu.gtceu.uipro.canvas.CanvasRect;
import com.gregtechceu.gtceu.uipro.canvas.CanvasView;
import com.gregtechceu.gtceu.uipro.canvas.ItemLayer;
import com.gregtechceu.gtceu.uipro.data.RPC;
import com.gregtechceu.gtceu.uipro.data.SyncValue;
import com.gregtechceu.gtceu.uipro.elements.InfoIcon;
import com.gregtechceu.gtceu.uipro.elements.ItemView;
import com.gregtechceu.gtceu.uipro.elements.ScrollerView;
import com.gregtechceu.gtceu.uipro.elements.TextField;
import com.gregtechceu.gtceu.uipro.elements.TextLine;
import com.gregtechceu.gtceu.uipro.render.UIDraw;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uipro.view.ZoomBar;
import com.gregtechceu.gtceu.uipro.window.MachineWindow;

import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.factory.HeldItemUIFactory;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.gto.datasynclib.datastream.codec.ByteBufCodecs;
import com.gto.datasynclib.datastream.codec.StreamCodec;
import com.mojang.blaze3d.systems.RenderSystem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;

@SuppressWarnings({ "rawtypes", "unchecked" })
public class ProspectorMapView extends UIElement {

    private static final Component SEARCH = Component.translatable("gtceu.prospector.ui.search");
    private static final Component OUT_OF_RANGE = Component.translatable("gtceu.prospector.ui.out_of_range");
    private static final Component HELP_WAYPOINT = Component.translatable("gtceu.prospector.ui.help.waypoint");
    private static final Component HELP_FILTER = Component.translatable("gtceu.prospector.ui.help.filter");
    private static final Component HELP_PICK = Component.translatable("gtceu.prospector.ui.help.pick");
    private static final int REGION_FILL = 0x3055FF55;
    private static final int REGION_EDGE = 0xFF2E9E3A;
    private static final int PENDING_COLOR = 0xC0FFD24A;
    public static final int MAP_CHUNKS = 11;
    private static final int SIDE_WIDTH = 120;
    private static final int ROW_HEIGHT = 16;
    private static final int MAP_MARGIN = 3;
    private static final int MAP_SIZE = MAP_CHUNKS * 16 + 2 * (MAP_MARGIN + 1);
    private static final int HOVER_COLOR = 0x4B6CF76C;
    private static final int GRID_LIGHT = 0xFFB4B4B4;
    private static final int GRID_DARK = 0xFF505050;
    private static final float MAX_SCALE = 4;

    private final int chunkRadius;
    private final int scanSide;
    private final int displaySide;
    private final int scanOffset;

    public record Region(int minX, int minZ, int maxX, int maxZ) {

        public static final Region NONE = new Region(0, 0, -1, -1);
        public static final StreamCodec<FriendlyByteBuf, Region> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Region::minX,
                ByteBufCodecs.VAR_INT, Region::minZ,
                ByteBufCodecs.VAR_INT, Region::maxX,
                ByteBufCodecs.VAR_INT, Region::maxZ,
                Region::new);

        public static Region of(int x1, int z1, int x2, int z2) {
            return new Region(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2));
        }

        public boolean isEmpty() {
            return maxX < minX || maxZ < minZ;
        }
    }

    public interface RegionPicker {

        Region current();

        void pick(Player player, Region region);
    }

    public record Options(Function<Player, BlockPos> center, boolean sideList, boolean drainHeld, int maxSize, int minChunks,
                          @Nullable RegionPicker picker) {

        public static final Options HELD = new Options(Player::blockPosition, true, true, Integer.MAX_VALUE, MAP_CHUNKS, null);

        public static Options machine(BlockPos center, int minChunks, RegionPicker picker) {
            var fixed = center.immutable();
            return new Options(player -> fixed, false, false, UISizes.CONTENT_WIDTH, minChunks | 1, picker);
        }
    }

    private final Options options;
    private int mapSize;
    @Nullable
    private final SyncValue<Region> region;
    @Nullable
    private final RPC<Region> pickRequest;
    private boolean hasPending;
    private int pendingX, pendingZ;
    private final ProspectorMode<?>[] modes;
    private final IntSupplier modeSource;
    private final BooleanSupplier darkSource;
    private int modeIndex;
    private ProspectorMode mode;
    private final MapCanvas canvas;
    private final ScrollerView list;
    private final Map<String, OreRow> rows = new LinkedHashMap<>();
    private final Map<String, Object> items = new LinkedHashMap<>();
    private final Queue<PacketProspecting> packets = new LinkedBlockingQueue<>();
    private String query = "";
    private String selected = ProspectingTexture.SELECTED_ALL;
    private boolean dark;
    private int centerChunkX, centerChunkZ, centerBlockX, centerBlockZ;
    private int chunkIndex;
    @Nullable
    @OnlyIn(Dist.CLIENT)
    private ProspectingTexture texture;
    private boolean textureLoaded;

    public ProspectorMapView(MachineWindow window, int chunkRadius, ProspectorMode<?>[] modes, IntSupplier modeSource, BooleanSupplier darkSource) {
        this(window, chunkRadius, modes, modeSource, darkSource, Options.HELD);
    }

    public ProspectorMapView(MachineWindow window, int chunkRadius, ProspectorMode<?>[] modes, IntSupplier modeSource, BooleanSupplier darkSource,
                             Options options) {
        this.options = options;
        this.chunkRadius = chunkRadius;
        this.scanSide = chunkRadius * 2 - 1;
        this.displaySide = Math.max(scanSide, options.minChunks());
        this.scanOffset = (displaySide - scanSide) / 2;
        this.modes = modes;
        this.modeSource = modeSource;
        this.darkSource = darkSource;
        this.modeIndex = currentMode();
        this.mode = modes[modeIndex];
        this.dark = darkSource.getAsBoolean();
        int limit = Math.min(MAP_SIZE, options.maxSize());
        int height = window.isRemote() ? Mth.clamp(MachineWindow.clientPageHeightLimit(false), Math.min(UISizes.CANVAS_MIN_SIZE, limit), limit) : limit;
        layout(l -> l.row().height(height).gapAll(UISizes.SECTION_GAP).alignCenter());

        mapSize = height;
        canvas = new MapCanvas(height);
        var search = TextField.of(SIDE_WIDTH, () -> query, this::search).setPlaceholder(SEARCH);
        list = new ScrollerView("prospector.list", SIDE_WIDTH, ROW_HEIGHT);
        list.setResizable(false);
        list.getLayoutStyle().flex(1);
        list.setBackground(UITheme.STATUS_PANEL);
        list.contentLayout(l -> l.paddingAll(UISizes.PANEL_PADDING));
        search.setClientSideWidget();
        list.setClientSideWidget();

        var side = UIElement.column(SIDE_WIDTH).layout(l -> l.height(height).gapAll(UISizes.GAP)).addChildren(
                TextLine.constant(SIDE_WIDTH, Component.translatable(mode.unlocalizedName)),
                search, list);
        if (options.sideList()) addChildren(canvas, side);
        else addChild(canvas);
        addSyncValue(SyncValue.ofBool(darkSource, dark)).onChanged(this::setDark);
        addSyncValue(SyncValue.ofInt(() -> modeIndex, modeIndex)).onChanged(this::applyMode);
        var picker = options.picker();
        if (picker != null) {
            region = addSyncValue(SyncValue.of(picker::current, Region.CODEC, Region.NONE));
            pickRequest = addRPC(Region.CODEC, picker::pick).limit(1);
        } else {
            region = null;
            pickRequest = null;
        }

        window.addTitleTool(() -> ZoomBar.title(canvas));
        if (picker != null) {
            window.addTitleTool(() -> InfoIcon.of(Level.NORMAL, HELP_PICK,
                    CanvasView.HELP_PAN, CanvasView.HELP_ZOOM));
        } else {
            window.addTitleTool(() -> InfoIcon.of(Level.NORMAL, HELP_FILTER, HELP_WAYPOINT,
                    CanvasView.HELP_PAN, CanvasView.HELP_ZOOM));
        }
    }

    private int currentMode() {
        return Mth.clamp(modeSource.getAsInt(), 0, modes.length - 1);
    }

    private void search(String text) {
        query = text;
        String needle = text.toLowerCase(Locale.ROOT);
        for (var row : rows.values()) {
            row.setDisplay(needle.isEmpty() || row.searchText.contains(needle));
        }
    }

    private void select(String uid) {
        selected = uid.equals(selected) ? ProspectingTexture.SELECTED_ALL : uid;
        if (isRemote() && texture != null) texture.setSelected(selected);
    }

    private void setDark(boolean value) {
        dark = value;
        if (isRemote() && texture != null) texture.setDarkMode(value);
    }

    private void applyMode(int index) {
        modeIndex = Mth.clamp(index, 0, modes.length - 1);
        mode = modes[modeIndex];
        if (!isRemote()) return;
        packets.clear();
        items.clear();
        rows.clear();
        list.clearAllScrollViewChildren();
        selected = ProspectingTexture.SELECTED_ALL;
        search(query);
        createTexture();
    }

    @Override
    protected void onUIClosed() {
        super.onUIClosed();
        if (isRemote() && texture != null) {
            var old = texture;
            texture = null;
            RenderSystem.recordRenderCall(old::releaseId);
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void createTexture() {
        if (texture != null) RenderSystem.recordRenderCall(texture::releaseId);
        texture = new ProspectingTexture(centerChunkX, centerChunkZ, centerBlockX, centerBlockZ,
                gui.entityPlayer.getVisualRotationYInDegrees(), mode, chunkRadius, dark);
        textureLoaded = false;
    }

    @OnlyIn(Dist.CLIENT)
    private void addItems(Object[][][] data) {
        for (int x = 0; x < mode.cellSize; x++) {
            for (int z = 0; z < mode.cellSize; z++) {
                for (var item : data[x][z]) {
                    String uid = mode.getUniqueID(item);
                    items.putIfAbsent(uid, item);
                    if (rows.containsKey(uid)) continue;
                    var row = new OreRow(uid, mode.getItemIcon(item), Component.translatable(mode.getDescriptionId(item)));
                    list.addScrollViewChild(row);
                    String needle = query.toLowerCase(Locale.ROOT);
                    if (!needle.isEmpty() && !row.searchText.contains(needle)) row.setDisplay(false);
                }
            }
        }
    }

    @Override
    public void writeInitialData(FriendlyByteBuf buffer) {
        var center = options.center().apply(gui.entityPlayer);
        buffer.writeVarInt(centerChunkX = SectionPos.blockToSectionCoord(center.getX()));
        buffer.writeVarInt(centerChunkZ = SectionPos.blockToSectionCoord(center.getZ()));
        buffer.writeVarInt(centerBlockX = center.getX());
        buffer.writeVarInt(centerBlockZ = center.getZ());
        super.writeInitialData(buffer);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void readInitialData(FriendlyByteBuf buffer) {
        centerChunkX = buffer.readVarInt();
        centerChunkZ = buffer.readVarInt();
        centerBlockX = buffer.readVarInt();
        centerBlockZ = buffer.readVarInt();
        createTexture();
        super.readInitialData(buffer);
    }

    @Override
    public void detectAndSendChanges() {
        int current = currentMode();
        if (current != modeIndex) {
            modeIndex = current;
            mode = modes[current];
            chunkIndex = 0;
        }
        super.detectAndSendChanges();
        scan();
    }

    private void scan() {
        var player = gui.entityPlayer;
        var level = player.level();
        var held = player.getItemInHand(gui.holder instanceof HeldItemUIFactory.HeldItemHolder holder ? holder.hand : InteractionHand.MAIN_HAND);
        while (chunkIndex < scanSide * scanSide) {
            if (options.drainHeld() && !player.isCreative() && held.getItem() instanceof IComponentItem componentItem) {
                for (var component : componentItem.getComponents()) {
                    if (component instanceof ProspectorScannerBehavior prospector && !prospector.drainEnergy(held, false)) {
                        player.closeContainer();
                        return;
                    }
                }
            }
            int ox = chunkIndex % scanSide - chunkRadius + 1;
            int oz = chunkIndex / scanSide - chunkRadius + 1;
            var chunk = level.getChunk(centerChunkX + ox, centerChunkZ + oz);
            if (mode == ProspectorMode.ORE) {
                ServerCache.instance.prospectAllInChunk(level.dimension(), chunk.getPos(), (ServerPlayer) player);
            }
            var packet = new PacketProspecting(centerChunkX + ox, centerChunkZ + oz, mode);
            mode.scan(packet.data, chunk);
            writeUpdateInfo(-1, packet::writePacketData);
            if (player instanceof ServerPlayer serverPlayer) {
                if (mode == ProspectorMode.FLUID && packet.data[0][0].length > 0) {
                    TeamProspectingService.onBedrockFluidDiscovered(serverPlayer, level.dimension(),
                            packet.chunkX, packet.chunkZ, (ProspectorMode.FluidInfo) packet.data[0][0][0]);
                } else if (mode == ProspectorMode.BEDROCK_ORE && packet.data[0][0].length > 0) {
                    TeamProspectingService.onBedrockOreDiscovered(serverPlayer, level.dimension(),
                            packet.chunkX, packet.chunkZ, (ProspectorMode.OreInfo[]) packet.data[0][0]);
                }
            }
            chunkIndex++;
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
        if (id != -1) {
            super.readUpdateInfo(id, buffer);
            return;
        }
        var packet = PacketProspecting.readPacketData(mode, buffer);
        if (Math.abs(packet.chunkX - centerChunkX) >= chunkRadius || Math.abs(packet.chunkZ - centerChunkZ) >= chunkRadius) return;
        packets.add(packet);
        var dimension = gui.entityPlayer.level().dimension();
        if (mode == ProspectorMode.FLUID && packet.data[0][0].length > 0) {
            GTClientCache.instance.addFluid(dimension, packet.chunkX, packet.chunkZ, (ProspectorMode.FluidInfo) packet.data[0][0][0]);
        } else if (mode == ProspectorMode.BEDROCK_ORE && packet.data[0][0].length > 0) {
            GTClientCache.instance.addBedrockOre(dimension, packet.chunkX, packet.chunkZ, (ProspectorMode.OreInfo[]) packet.data[0][0]);
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void updateScreen() {
        super.updateScreen();
        while (!packets.isEmpty()) {
            var packet = packets.poll();
            if (texture != null) {
                texture.updateTexture(packet);
                textureLoaded = true;
            }
            addItems(packet.data);
        }
    }

    private boolean inScan(int cx, int cz) {
        return cx >= scanOffset && cz >= scanOffset && cx < scanOffset + scanSide && cz < scanOffset + scanSide;
    }

    private final class OreRow extends UIElement {

        private final String uid;
        private final String searchText;

        private OreRow(String uid, IGuiTexture icon, Component name) {
            this.uid = uid;
            this.searchText = (name.getString() + " " + uid).toLowerCase(Locale.ROOT);
            var text = TextLine.constant(0, name);
            text.layout(l -> l.flex(1));
            layout(l -> l.row().height(ROW_HEIGHT).gapAll(UISizes.GAP).alignCenter());
            addChildren(ItemView.of(ROW_HEIGHT, icon), text);
            setSelected(() -> uid.equals(selected));
            rows.put(uid, this);
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (isMouseOverElement(mouseX, mouseY)) {
                select(uid);
                playButtonClickSound();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            if (isMouseOverElement(mouseX, mouseY)) {
                RenderSystem.colorMask(true, true, true, false);
                graphics.fill(getPositionX(), getPositionY(), getPositionX() + getSizeWidth(), getPositionY() + getSizeHeight(), UITheme.SLOT_HOVER_OVERLAY);
                RenderSystem.colorMask(true, true, true, true);
            }
            super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
        }
    }

    private final class MapCanvas extends CanvasView {

        private MapCanvas(int size) {
            super("prospector.map", size, size);
            setResizable(false);
            setRememberView(false);
            setGrid(null);
            setClampInside(true);
            setFitPadding(0);
            setLodThresholds(0, 0);
            setScaleRange(0.01f, MAX_SCALE);
            setMinScaleFits(true);
            setMaxFitScale(MAX_SCALE);
            setInitialView(view -> {
                if (options.picker() == null) view.fitContent(false);
                else view.fit(CanvasRect.of(displaySide * 8 - mapSize / 2f, displaySide * 8 - mapSize / 2f, mapSize, mapSize), 0, 1, false);
            });
            setScene(view -> {
                var cells = new ItemLayer<ChunkCell>();
                for (int cz = 0; cz < displaySide; cz++) {
                    for (int cx = 0; cx < displaySide; cx++) cells.add(new ChunkCell(cx, cz, inScan(cx, cz)));
                }
                view.addLayer(new MapLayer()).addLayer(cells);
                if (options.picker() != null) view.addLayer(new RegionLayer());
            });
            setOnClientItemClick((item, button, worldX, worldZ) -> {
                if (!(item instanceof ChunkCell cell) || !cell.inScan) return;
                if (options.picker() != null) pickCorner(button, worldX, worldZ);
                else if (button == 0) addWaypoint(worldX, worldZ);
            });
        }

        @OnlyIn(Dist.CLIENT)
        private void pickCorner(int button, float worldX, float worldZ) {
            if (button != 0) {
                hasPending = false;
                return;
            }
            int x = toBlockX(worldX), z = toBlockZ(worldZ);
            if (!hasPending) {
                hasPending = true;
                pendingX = x;
                pendingZ = z;
                return;
            }
            hasPending = false;
            if (pickRequest != null) pickRequest.send(Region.of(pendingX, pendingZ, x, z));
        }

        @OnlyIn(Dist.CLIENT)
        private void addWaypoint(float worldX, float worldZ) {
            if (!WaypointManager.isActive() || texture == null) return;
            int localX = Mth.floor(worldX) - scanOffset * 16, localZ = Mth.floor(worldZ) - scanOffset * 16;
            if (localX < 0 || localZ < 0 || localX >= scanSide * 16 || localZ >= scanSide * 16) return;
            var waypoint = waypointAt(localX, localZ);
            MutableComponent veinName = Component.literal(waypoint.name());
            veinName.setStyle(veinName.getStyle().withColor(waypoint.color()));
            var player = gui.entityPlayer;
            WaypointManager.setWaypoint(new ChunkPos(waypoint.position()).toString(), waypoint.name(), waypoint.color(), player.level().dimension(),
                    waypoint.position().getX(), waypoint.position().getY(), waypoint.position().getZ());
            player.displayClientMessage(Component.translatable("behavior.prospector.added_waypoint", veinName), false);
        }

        @OnlyIn(Dist.CLIENT)
        private Waypoint waypointAt(int localX, int localZ) {
            int cx = localX >> 4, cz = localZ >> 4;
            int offsetX = localX & 15, offsetZ = localZ & 15;
            int xPos = ((centerChunkX + cx - (chunkRadius - 1)) << 4) + offsetX;
            int zPos = ((centerChunkZ + cz - (chunkRadius - 1)) << 4) + offsetZ;
            var level = gui.entityPlayer.level();
            var pos = new BlockPos(xPos, level.getHeight(Heightmap.Types.WORLD_SURFACE, xPos, zPos), zPos);
            if (!texture.getSelected().equals(ProspectingTexture.SELECTED_ALL)) {
                var item = items.get(texture.getSelected());
                if (item != null) {
                    return new Waypoint(pos, Component.translatable(mode.getDescriptionId(item)).getString(), mode.getItemColor(item));
                }
            }
            var hovered = texture.data[cx * mode.cellSize + offsetX * mode.cellSize / 16][cz * mode.cellSize + offsetZ * mode.cellSize / 16];
            if (hovered != null && hovered.length != 0) {
                return new Waypoint(pos, Component.translatable(mode.getDescriptionId(hovered[0])).getString(), mode.getItemColor(hovered[0]));
            }
            var veins = GTClientCache.instance.getNearbyVeins(level.dimension(), pos, 32);
            if (!veins.isEmpty()) {
                veins.sort((a, b) -> (int) (a.center().distToCenterSqr(xPos, a.center().getY(), zPos) - b.center().distToCenterSqr(xPos, b.center().getY(), zPos)));
                var vein = veins.getFirst();
                return new Waypoint(pos, OreRenderLayer.getName(vein).getString(), OreRenderLayer.getIcon(vein).color() & 0xFFFFFF);
            }
            return new Waypoint(pos, "Depleted Vein", 10027008);
        }
    }

    private final class MapLayer implements CanvasLayer {

        @Override
        @OnlyIn(Dist.CLIENT)
        public void draw(CanvasPainter painter, @Nullable CanvasItem hovered) {
            int size = displaySide * 16;
            painter.fill(0, 0, size, size, dark ? ColorPattern.GRAY.color : ColorPattern.WHITE.color);
            painter.flush();
            var graphics = painter.graphics();
            if (texture != null) {
                if (!textureLoaded) {
                    texture.load();
                    textureLoaded = true;
                }
                texture.draw(graphics, scanOffset * 16, scanOffset * 16);
            }
            int line = dark ? GRID_DARK : GRID_LIGHT;
            for (int i = 0; i < displaySide; i++) {
                painter.fill(i * 16, 0, i * 16 + 1, size, line);
                painter.fill(0, i * 16, size, i * 16 + 1, line);
            }
            painter.flush();
            for (int cz = 0; cz < displaySide; cz++) {
                for (int cx = 0; cx < displaySide; cx++) {
                    if (!inScan(cx, cz)) UIDraw.disabledHatch(graphics, cx * 16, cz * 16, 17, 17);
                }
            }
        }

        @Override
        public CanvasRect bounds() {
            return CanvasRect.of(0, 0, displaySide * 16, displaySide * 16);
        }
    }

    private final class ChunkCell implements CanvasItem {

        private final int cx, cz;
        private final boolean inScan;
        private final CanvasRect bounds;

        private ChunkCell(int cx, int cz, boolean inScan) {
            this.cx = cx;
            this.cz = cz;
            this.inScan = inScan;
            this.bounds = CanvasRect.of(cx * 16, cz * 16, 16, 16);
        }

        @Override
        public CanvasRect bounds() {
            return bounds;
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawShape(CanvasPainter painter, boolean hovered) {
            if (hovered && inScan) painter.fill(bounds, HOVER_COLOR);
        }

        @Override
        public List<Component> tooltip() {
            if (!inScan) return Collections.singletonList(OUT_OF_RANGE);
            List<Component> tooltips = new ArrayList<>();
            tooltips.add(Component.translatable(mode.unlocalizedName));
            if (texture != null) {
                int x = cx - scanOffset, z = cz - scanOffset;
                List<Object[]> cell = new ArrayList<>();
                for (int i = 0; i < mode.cellSize; i++) {
                    for (int j = 0; j < mode.cellSize; j++) {
                        var entry = texture.data[x * mode.cellSize + i][z * mode.cellSize + j];
                        if (entry != null) cell.add(entry);
                    }
                }
                mode.appendTooltips(cell, tooltips, texture.getSelected());
            }
            return tooltips;
        }
    }

    private int originX() {
        return (centerChunkX - (chunkRadius - 1) - scanOffset) << 4;
    }

    private int originZ() {
        return (centerChunkZ - (chunkRadius - 1) - scanOffset) << 4;
    }

    private int toBlockX(float worldX) {
        return originX() + Mth.floor(worldX);
    }

    private int toBlockZ(float worldZ) {
        return originZ() + Mth.floor(worldZ);
    }

    private final class RegionLayer implements CanvasLayer {

        @Override
        @OnlyIn(Dist.CLIENT)
        public void draw(CanvasPainter painter, @Nullable CanvasItem hovered) {
            var current = region == null ? Region.NONE : region.getValue();
            if (!current.isEmpty()) {
                var rect = CanvasRect.of(current.minX() - originX(), current.minZ() - originZ(), current.maxX() - current.minX() + 1, current.maxZ() - current.minZ() + 1);
                painter.fill(rect, REGION_FILL);
                painter.outline(rect, 1, REGION_EDGE);
            }
            if (hasPending) painter.fill(CanvasRect.of(pendingX - originX(), pendingZ - originZ(), 1, 1), PENDING_COLOR);
            painter.flush();
        }

        @Override
        public CanvasRect bounds() {
            return CanvasRect.of(0, 0, displaySide * 16, displaySide * 16);
        }
    }

    private record Waypoint(BlockPos position, String name, int color) {}

    public static boolean isOpen(ModularUI ui) {
        for (var widget : ui.getFlatVisibleWidgetCollection()) {
            if (widget instanceof ProspectorMapView) return true;
        }
        return false;
    }
}
