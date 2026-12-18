package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.marrybye.mbui.ui.UiBackground;
import com.marrybye.mbui.ui.UiBreadcrumb;
import com.marrybye.mbui.ui.UiButton;
import com.marrybye.mbui.ui.UiChunkMap;
import com.marrybye.mbui.ui.UiComponent;
import com.marrybye.mbui.ui.UiContextMenu;
import com.marrybye.mbui.ui.UiIcons;
import com.marrybye.mbui.ui.UiPanel;
import com.marrybye.mbui.ui.UiScrollList;
import com.marrybye.mbui.ui.UiText;
import com.marrybye.mbui.ui.UiTextButton;
import com.marrybye.mbui.ui.UiTextField;
import com.marrybye.mbui.ui.UiTheme;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.api.ClimateBands;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.api.PreviewDataProvider;
import com.marrybye.worldclimatecontroller.api.PreviewDataSource;
import com.marrybye.worldclimatecontroller.api.PreviewRegistry;
import com.marrybye.worldclimatecontroller.api.PreviewRequest;
import com.marrybye.worldclimatecontroller.api.PreviewStructure;
import com.marrybye.worldclimatecontroller.api.PreviewStructureSource;
import com.marrybye.worldclimatecontroller.common.WccFallbackPreviewSource;
import com.marrybye.worldclimatecontroller.network.PacketClimateTeleport;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

/**
 * Shared WCC preview screen opened by {@code /wcc_preview} and from the RWG create-world button. It renders MBUI's
 * region/chunk map with relief, temperature, height and biome modes, background-aggregated region/chunk tooltips,
 * right-click copy/teleport actions and an optional create-world seed editor.
 */
public class GuiWccPreview extends GuiScreen {

    private static final int REGION_SIZE_CHUNKS = 8;
    private static final float MIN_ZOOM = 0.0625F;
    private static final float MAX_ZOOM = 32.0F;
    private static final float DEFAULT_ZOOM = 2.0F;
    private static final float CHUNK_DETAIL_ZOOM = 4.0F;
    private static final int MAX_MAP_TEXELS = 8192;
    private static final int TOOLTIP_MAX_WIDTH = 260;
    private static final long REFRESH_INTERVAL_MS = 80L;

    private final boolean createWorldMode;
    private final boolean canTeleport;
    private final GuiScreen parent;
    private final String providerId;
    private final String contextToken;
    private final PreviewSeedBridge seedBridge;

    private String seedText;
    private long activeSeed;
    private String activeProviderLabel = "wcc";

    private PreviewDataSource source;
    private PreviewCache cache;
    private long dataSeed = Long.MIN_VALUE;
    private int dataRegionSize = -1;
    private boolean dataRefreshPending;
    private long lastDataRefreshMs;
    private PreviewMode mode = PreviewMode.RELIEF;
    private List<PreviewStructure> structures = Collections.emptyList();
    private List<UiChunkMap.Marker> structureMarkers = Collections.emptyList();
    private int scannedMinChunkX = Integer.MIN_VALUE;
    private int scannedMinChunkZ = Integer.MIN_VALUE;
    private int scannedMaxChunkX = Integer.MIN_VALUE;
    private int scannedMaxChunkZ = Integer.MIN_VALUE;
    private final Object structureLock = new Object();
    private int structureScanToken;
    private Thread structureScanThread;
    private boolean structureScanning;
    private volatile StructureScanResult pendingStructureResult;

    private static final class StructureScanResult {

        final int token;
        final int minChunkX;
        final int minChunkZ;
        final int maxChunkX;
        final int maxChunkZ;
        final List<PreviewStructure> structures;

        StructureScanResult(int token, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ,
            List<PreviewStructure> structures) {
            this.token = token;
            this.minChunkX = minChunkX;
            this.minChunkZ = minChunkZ;
            this.maxChunkX = maxChunkX;
            this.maxChunkZ = maxChunkZ;
            this.structures = structures;
        }
    }

    private int centerChunkX;
    private int centerChunkZ;
    private int hoveredCellX;
    private int hoveredCellZ;
    private boolean hoveredIsRegion;
    private int selectedCellX;
    private int selectedCellZ;
    private boolean selectedIsRegion;
    private boolean hasSelection;

    private boolean mapConfigured;
    private boolean seedFieldReady;
    private boolean lastHoverState;

    private final UiBackground background = new UiBackground();
    private final UiBreadcrumb breadcrumb = new UiBreadcrumb();
    private final UiPanel leftPanel = new UiPanel();
    private final UiChunkMap chunkMap = new UiChunkMap();
    private final UiTextField seedField = new UiTextField();
    private final UiText seedLabel = new UiText("").setShadow(true)
        .setColor(UiTheme.TEXT_MUTED);
    private final UiScrollList infoList = new UiScrollList().setRowHeight(10);
    private final List<UiTextButton> modeButtons = new ArrayList<UiTextButton>();
    private final UiButton randomSeedButton = new UiButton("").setIcon(UiIcons.REFRESH);
    private final UiButton generateSeedButton = new UiButton("").setIcon(UiIcons.CHECK);
    private final UiButton zoomOutButton = new UiButton("").setIcon(UiIcons.REMOVE);
    private final UiButton zoomInButton = new UiButton("").setIcon(UiIcons.ADD);
    private final UiButton centerButton = new UiButton("").setIcon(UiIcons.PLACE);
    private final UiButton closeButton = new UiButton("").setIcon(UiIcons.CROSS);

    /** In-game preview opened by {@code /wcc_preview}. */
    public GuiWccPreview(long seed, int centerChunkX, int centerChunkZ, boolean canTeleport, String providerId,
        String contextToken) {
        this.createWorldMode = false;
        this.canTeleport = canTeleport;
        this.parent = null;
        this.providerId = providerId == null ? "" : providerId;
        this.contextToken = contextToken == null ? "" : contextToken;
        this.seedBridge = null;
        this.seedText = Long.toString(seed);
        this.activeSeed = seed;
        this.centerChunkX = centerChunkX;
        this.centerChunkZ = centerChunkZ;
        this.hoveredCellX = centerChunkX;
        this.hoveredCellZ = centerChunkZ;
        this.selectedCellX = centerChunkX;
        this.selectedCellZ = centerChunkZ;
        this.hasSelection = false;
    }

    /** Create-world preview opened from the RWG customize button. */
    public GuiWccPreview(GuiScreen parent, String providerId, String contextToken, String seedText,
        PreviewSeedBridge seedBridge) {
        this.createWorldMode = true;
        this.canTeleport = false;
        this.parent = parent;
        this.providerId = providerId == null ? "" : providerId;
        this.contextToken = contextToken == null ? "" : contextToken;
        this.seedBridge = seedBridge;
        this.seedText = seedText == null ? "" : seedText;
        this.activeSeed = parseSeed(this.seedText);
        this.centerChunkX = 0;
        this.centerChunkZ = 0;
        this.hoveredCellX = 0;
        this.hoveredCellZ = 0;
        this.selectedCellX = 0;
        this.selectedCellZ = 0;
    }

    private static long parseSeed(String text) {
        if (text == null || text.trim()
            .isEmpty()) {
            return 0L;
        }
        String trimmed = text.trim();
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException ignored) {
            return trimmed.hashCode();
        }
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int margin = UiTheme.MARGIN;
        int top = 28;
        int bottom = 34;
        int mapGap = 8;

        int maxLeft = Math.max(120, width - margin * 2 - mapGap - 120);
        int leftWidth = Math.min(Math.min(230, maxLeft), Math.max(170, width / 4));
        int mapAreaX = margin + leftWidth + mapGap;
        int mapAreaY = top;
        int mapAreaWidth = Math.max(80, width - margin - mapAreaX);
        int mapAreaHeight = Math.max(80, height - bottom - mapAreaY);

        background.x = 0;
        background.y = 0;
        background.width = width;
        background.height = height;

        leftPanel.x = margin;
        leftPanel.y = top;
        leftPanel.width = leftWidth;
        leftPanel.height = Math.max(80, height - bottom - top);
        leftPanel.setClip(true);
        leftPanel.clearChildren();

        int contentX = leftPanel.contentX();
        int contentY = leftPanel.contentY();
        int contentWidth = leftPanel.contentWidth();
        int contentBottom = top + leftPanel.height - UiTheme.PANEL_PADDING;

        if (!mapConfigured) {
            chunkMap.setRegionSizeChunks(REGION_SIZE_CHUNKS)
                .setChunkDetailZoom(CHUNK_DETAIL_ZOOM)
                .setZoomLimits(MIN_ZOOM, MAX_ZOOM)
                .setZoom(DEFAULT_ZOOM)
                .setMaxTexels(MAX_MAP_TEXELS)
                .setDrawGrid(true)
                .setDrawTooltip(true);
            chunkMap.setCenterChunk(centerChunkX, centerChunkZ);
            mapConfigured = true;
        }
        chunkMap.x = mapAreaX;
        chunkMap.y = mapAreaY;
        chunkMap.width = mapAreaWidth;
        chunkMap.height = mapAreaHeight;
        chunkMap.setTooltipMaxWidth(TOOLTIP_MAX_WIDTH);
        chunkMap.setCellColorProvider((cellX, cellZ, region) -> colorAt(cellX, cellZ, region));
        chunkMap.setCellTooltipProvider((cellX, cellZ, region) -> describeCell(cellX, cellZ, region));
        chunkMap.setCellHoverListener((cellX, cellZ, region, button) -> {
            hoveredCellX = cellX;
            hoveredCellZ = cellZ;
            hoveredIsRegion = region;
            updateInfoText();
        });
        chunkMap.setCellClickListener((cellX, cellZ, region, button) -> {
            selectedCellX = cellX;
            selectedCellZ = cellZ;
            selectedIsRegion = region;
            hasSelection = true;
            hoveredCellX = cellX;
            hoveredCellZ = cellZ;
            hoveredIsRegion = region;
            updateInfoText();
        });
        chunkMap.setCellContextMenuProvider((cellX, cellZ, region) -> contextMenuItems(cellX, cellZ, region));
        chunkMap.setMarkerProvider(() -> structureMarkers);

        int cursorY = contentY;
        if (createWorldMode) {
            seedLabel.x = contentX;
            seedLabel.y = cursorY;
            seedLabel.width = contentWidth;
            seedLabel.setText(translate("wcc.preview.seed"));
            seedLabel.visible = true;
            seedLabel.enabled = true;
            cursorY += 11;

            seedField.x = contentX;
            seedField.y = cursorY;
            seedField.width = contentWidth;
            seedField.height = UiTheme.TEXT_FIELD_HEIGHT;
            seedField.visible = true;
            seedField.enabled = true;
            if (!seedFieldReady) {
                seedField.setText(seedText);
                seedField.setMaxLength(32);
                seedFieldReady = true;
            }
            cursorY += seedField.height + 4;

            randomSeedButton.x = contentX;
            randomSeedButton.y = cursorY;
            randomSeedButton.width = contentWidth;
            randomSeedButton.height = UiTheme.BUTTON_HEIGHT;
            randomSeedButton.setLabel(translate("wcc.preview.seed.random"));
            randomSeedButton.setOnPress(() -> randomizeSeed());
            randomSeedButton.visible = true;
            randomSeedButton.enabled = true;
            cursorY += UiTheme.BUTTON_HEIGHT + 4;

            generateSeedButton.x = contentX;
            generateSeedButton.y = cursorY;
            generateSeedButton.width = contentWidth;
            generateSeedButton.height = UiTheme.BUTTON_HEIGHT;
            generateSeedButton.setLabel(translate("wcc.preview.seed.generate"));
            generateSeedButton.setOnPress(() -> regenerateFromSeed());
            generateSeedButton.visible = true;
            generateSeedButton.enabled = true;
            cursorY += UiTheme.BUTTON_HEIGHT + 6;
        } else {
            seedLabel.visible = false;
            seedField.visible = false;
            randomSeedButton.visible = false;
            generateSeedButton.visible = false;
        }

        modeButtons.clear();
        PreviewMode[] modes = PreviewMode.values();
        for (PreviewMode current : modes) {
            final PreviewMode selectedMode = current;
            UiTextButton button = new UiTextButton(translate(current.labelKey)).setIcon(current.icon)
                .setSelected(mode == current)
                .setOnPress(() -> setMode(selectedMode));
            button.x = contentX;
            button.y = cursorY;
            button.width = contentWidth;
            button.height = 20;
            modeButtons.add(button);
            cursorY += 22;
        }
        cursorY += 2;
        infoList.x = contentX;
        infoList.y = cursorY;
        infoList.width = contentWidth;
        infoList.height = Math.max(10, contentBottom - cursorY);
        infoList.setRowHeight(10);
        infoList.visible = true;
        infoList.enabled = true;

        if (createWorldMode) {
            leftPanel.add(seedLabel);
            leftPanel.add(seedField);
            leftPanel.add(randomSeedButton);
            leftPanel.add(generateSeedButton);
        }
        for (UiTextButton button : modeButtons) {
            leftPanel.add(button);
        }
        leftPanel.add(infoList);

        breadcrumb.x = margin;
        breadcrumb.y = 8;
        breadcrumb.width = mathMax(1, width - margin * 2);
        breadcrumb.height = 12;
        updateBreadcrumb();

        int buttonY = height - 26;
        closeButton.height = UiTheme.BUTTON_HEIGHT;
        closeButton.setLabel(translate(createWorldMode ? "wcc.preview.apply_back" : "wcc.preview.close"));
        closeButton.setOnPress(() -> closeScreen());
        closeButton.width = Math.max(60, closeButton.preferredWidth());
        closeButton.x = width - margin - closeButton.width;
        closeButton.y = buttonY;

        centerButton.height = UiTheme.BUTTON_HEIGHT;
        centerButton.setLabel(translate("wcc.preview.center"));
        centerButton.setOnPress(() -> recenterToPlayer());
        centerButton.width = Math.max(60, centerButton.preferredWidth());
        centerButton.visible = !createWorldMode;
        centerButton.enabled = !createWorldMode;
        centerButton.x = closeButton.x - 4 - centerButton.width;
        centerButton.y = buttonY;

        zoomOutButton.height = UiTheme.BUTTON_HEIGHT;
        zoomOutButton.setLabel(translate("wcc.preview.zoom_out"));
        zoomOutButton.setOnPress(() -> zoomCentered(-1));
        zoomOutButton.width = Math.max(20, zoomOutButton.preferredWidth());
        zoomOutButton.x = margin;
        zoomOutButton.y = buttonY;

        zoomInButton.height = UiTheme.BUTTON_HEIGHT;
        zoomInButton.setLabel(translate("wcc.preview.zoom_in"));
        zoomInButton.setOnPress(() -> zoomCentered(1));
        zoomInButton.width = Math.max(20, zoomInButton.preferredWidth());
        zoomInButton.x = zoomOutButton.x + zoomOutButton.width + 4;
        zoomInButton.y = buttonY;

        ensureData();
        ensureStructures();
        updateInfoText();
    }

    private static int mathMax(int a, int b) {
        return a > b ? a : b;
    }

    private void ensureData() {
        if (cache != null && dataSeed == activeSeed && dataRegionSize == chunkMap.getRegionSizeChunks()) {
            return;
        }
        cancelStructureScan();
        structures = Collections.emptyList();
        structureMarkers = Collections.emptyList();
        resetScannedStructureArea();
        if (cache != null) {
            cache.close();
            cache = null;
        }
        source = null;
        activeProviderLabel = "wcc";
        PreviewDataProvider provider = providerId.isEmpty() ? null : PreviewRegistry.get(providerId);
        if (provider != null) {
            try {
                source = provider.createDataSource(new PreviewRequest(activeSeed, provider.getId(), contextToken));
                if (source != null) {
                    activeProviderLabel = provider.getId();
                }
            } catch (Throwable throwable) {
                WorldClimateController.LOG
                    .warn("Failed to create preview source for provider {}; using WCC fallback", providerId, throwable);
                source = null;
            }
        }
        if (source == null) {
            source = new WccFallbackPreviewSource(activeSeed);
            activeProviderLabel = "wcc";
        }
        cache = new PreviewCache(activeSeed, source, chunkMap.getRegionSizeChunks());
        dataSeed = activeSeed;
        dataRegionSize = chunkMap.getRegionSizeChunks();
        dataRefreshPending = true;
        chunkMap.invalidate();
    }

    private void rebuildData() {
        dataSeed = Long.MIN_VALUE;
        dataRegionSize = -1;
        ensureData();
        ensureStructures();
        updateBreadcrumb();
        updateInfoText();
    }

    private void resetScannedStructureArea() {
        scannedMinChunkX = Integer.MIN_VALUE;
        scannedMinChunkZ = Integer.MIN_VALUE;
        scannedMaxChunkX = Integer.MIN_VALUE;
        scannedMaxChunkZ = Integer.MIN_VALUE;
    }

    private void cancelStructureScan() {
        synchronized (structureLock) {
            structureScanToken++;
            pendingStructureResult = null;
        }
        if (structureScanThread != null) {
            structureScanThread.interrupt();
            structureScanThread = null;
        }
        structureScanning = false;
    }

    private void ensureStructures() {
        if (!(source instanceof PreviewStructureSource) || structureScanning) {
            return;
        }
        int halfVisible = (int) Math
            .ceil(Math.max(chunkMap.getVisibleChunkWidth(), chunkMap.getVisibleChunkHeight()) / 2.0D);
        int half = Math.max(192, Math.min(512, halfVisible + 64));
        int centerX = chunkMap.getCenterChunkX();
        int centerZ = chunkMap.getCenterChunkZ();
        final int minX = centerX - half;
        final int maxX = centerX + half;
        final int minZ = centerZ - half;
        final int maxZ = centerZ + half;
        if (scannedMinChunkX != Integer.MIN_VALUE && minX >= scannedMinChunkX
            && maxX <= scannedMaxChunkX
            && minZ >= scannedMinChunkZ
            && maxZ <= scannedMaxChunkZ) {
            return;
        }
        final PreviewStructureSource structureSource = (PreviewStructureSource) source;
        final int token;
        synchronized (structureLock) {
            token = ++structureScanToken;
        }
        structureScanning = true;
        Thread thread = new Thread(new Runnable() {

            @Override
            public void run() {
                List<PreviewStructure> found;
                try {
                    found = structureSource.scanStructures(minX, minZ, maxX, maxZ);
                } catch (Throwable ignored) {
                    found = Collections.emptyList();
                }
                if (Thread.currentThread()
                    .isInterrupted()) {
                    return;
                }
                List<PreviewStructure> result = found == null ? Collections.<PreviewStructure>emptyList() : found;
                synchronized (structureLock) {
                    if (token == structureScanToken) {
                        pendingStructureResult = new StructureScanResult(token, minX, minZ, maxX, maxZ, result);
                    }
                }
            }
        }, "WCC-Preview-Structures");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        structureScanThread = thread;
        thread.start();
    }

    private void applyPendingStructureResult() {
        StructureScanResult pending = pendingStructureResult;
        if (pending == null) {
            return;
        }
        pendingStructureResult = null;
        if (pending.token != structureScanToken || cache == null) {
            return;
        }
        structureScanning = false;
        structureScanThread = null;
        structures = pending.structures;
        scannedMinChunkX = pending.minChunkX;
        scannedMinChunkZ = pending.minChunkZ;
        scannedMaxChunkX = pending.maxChunkX;
        scannedMaxChunkZ = pending.maxChunkZ;
        rebuildStructureMarkers();
        updateInfoText();
        ensureStructures();
    }

    private void rebuildStructureMarkers() {
        if (structures.isEmpty()) {
            structureMarkers = Collections.emptyList();
            return;
        }
        List<UiChunkMap.Marker> markers = new ArrayList<UiChunkMap.Marker>(structures.size());
        for (PreviewStructure structure : structures) {
            int size = "monument".equals(structure.getTypeId()) ? 5 : 3;
            markers.add(
                new UiChunkMap.Marker(
                    structure.getBlockX() / 16.0D,
                    structure.getBlockZ() / 16.0D,
                    PreviewPalette.structureColor(structure.getTypeId()),
                    size));
        }
        structureMarkers = markers;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        cancelStructureScan();
        if (cache != null) {
            cache.close();
            cache = null;
        }
        source = null;
        chunkMap.dispose();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return createWorldMode;
    }

    private void closeScreen() {
        if (createWorldMode) {
            if (seedFieldReady) {
                seedText = seedField.getText()
                    .trim();
            }
            if (seedBridge != null) {
                seedBridge.applySeed(seedText);
            }
            mc.displayGuiScreen(parent);
        } else {
            mc.displayGuiScreen(null);
        }
    }

    private void randomizeSeed() {
        long random = new Random().nextLong();
        seedText = Long.toString(random);
        seedField.setText(seedText);
        seedField.setFocused(false);
        activeSeed = random;
        rebuildData();
    }

    private void regenerateFromSeed() {
        if (!createWorldMode || !seedFieldReady) {
            return;
        }
        seedText = seedField.getText()
            .trim();
        activeSeed = parseSeed(seedText);
        seedField.setText(seedText);
        seedField.setFocused(false);
        rebuildData();
    }

    private void setMode(PreviewMode newMode) {
        if (newMode == null || mode == newMode) {
            return;
        }
        mode = newMode;
        for (int i = 0; i < modeButtons.size(); i++) {
            PreviewMode current = PreviewMode.values()[i];
            modeButtons.get(i)
                .setSelected(current == mode);
        }
        chunkMap.invalidate();
        updateBreadcrumb();
        updateInfoText();
    }

    private void updateBreadcrumb() {
        List<UiBreadcrumb.Segment> segments = new ArrayList<UiBreadcrumb.Segment>();
        segments.add(new UiBreadcrumb.Segment(translate("wcc.preview.title"), null));
        segments.add(new UiBreadcrumb.Segment(translate(mode.labelKey), null));
        segments.add(
            new UiBreadcrumb.Segment(
                StatCollector.translateToLocalFormatted("wcc.preview.crumb.center_chunk", centerChunkX, centerChunkZ),
                null));
        breadcrumb.setSegments(segments);
    }

    private int colorAt(int cellX, int cellZ, boolean region) {
        if (cache == null) {
            return PreviewPalette.placeholderColor();
        }
        PreviewCell cell = cache.getOrRequest(cellX, cellZ, region);
        if (cell == null) {
            return PreviewPalette.placeholderColor();
        }
        float shade = 1.0F;
        if (mode == PreviewMode.RELIEF && !cell.isError()) {
            PreviewCell west = cache.getCached(cellX - 1, cellZ, region);
            PreviewCell east = cache.getCached(cellX + 1, cellZ, region);
            PreviewCell north = cache.getCached(cellX, cellZ - 1, region);
            PreviewCell south = cache.getCached(cellX, cellZ + 1, region);
            if (west != null && east != null
                && north != null
                && south != null
                && !west.isError()
                && !east.isError()
                && !north.isError()
                && !south.isError()) {
                float dx = (west.avgHeight - east.avgHeight) * 0.035F;
                float dz = (north.avgHeight - south.avgHeight) * 0.035F;
                shade = clamp(1.0F + dx * 0.75F + dz * 0.55F, 0.72F, 1.28F);
            }
        }
        return PreviewPalette.colorForMode(cell, mode, shade);
    }

    private List<UiContextMenu.Item> contextMenuItems(final int cellX, final int cellZ, boolean region) {
        final int blockX;
        final int blockZ;
        if (region) {
            int centerChunk = chunkMap.regionCenterChunk(cellX);
            blockX = centerChunk * 16 + 8;
            blockZ = chunkMap.regionCenterChunk(cellZ) * 16 + 8;
        } else {
            blockX = cellX * 16 + 8;
            blockZ = cellZ * 16 + 8;
        }
        List<UiContextMenu.Item> items = new ArrayList<UiContextMenu.Item>();
        items.add(
            new UiContextMenu.Item(
                translate("wcc.preview.context.copy_coords"),
                UiIcons.COPY,
                () -> { GuiScreen.setClipboardString(blockX + " " + blockZ); }));
        items.add(
            new UiContextMenu.Item(
                translate("wcc.preview.context.teleport"),
                UiIcons.TELEPORT,
                () -> { teleportTo(blockX, blockZ); }).setEnabled(inGameTeleportAllowed()));
        return items;
    }

    private boolean inGameTeleportAllowed() {
        return !createWorldMode && canTeleport;
    }

    private void teleportTo(int blockX, int blockZ) {
        if (!inGameTeleportAllowed()) {
            return;
        }
        WccNetwork.CHANNEL.sendToServer(new PacketClimateTeleport(blockX, blockZ));
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    private void recenterToPlayer() {
        if (createWorldMode || mc == null || mc.thePlayer == null) {
            return;
        }
        centerChunkX = ((int) Math.floor(mc.thePlayer.posX)) >> 4;
        centerChunkZ = ((int) Math.floor(mc.thePlayer.posZ)) >> 4;
        chunkMap.setCenterChunk(centerChunkX, centerChunkZ);
        hasSelection = false;
        syncView();
    }

    private List<String> describeCell(int cellX, int cellZ, boolean region) {
        List<String> lines = new ArrayList<String>();
        if (cache == null) {
            lines.add(EnumChatFormatting.GRAY + translate("wcc.preview.tooltip.loading"));
            return lines;
        }
        PreviewCell cell = cache.getOrRequest(cellX, cellZ, region);
        int regionSize = chunkMap.getRegionSizeChunks();
        int minChunkX;
        int maxChunkX;
        int minChunkZ;
        int maxChunkZ;
        if (region) {
            minChunkX = cellX * regionSize;
            maxChunkX = minChunkX + regionSize - 1;
            minChunkZ = cellZ * regionSize;
            maxChunkZ = minChunkZ + regionSize - 1;
            int minBlockX = minChunkX * 16;
            int maxBlockX = maxChunkX * 16 + 15;
            int minBlockZ = minChunkZ * 16;
            int maxBlockZ = maxChunkZ * 16 + 15;
            lines.add(EnumChatFormatting.AQUA + translate("wcc.preview.tooltip.region", cellX, cellZ));
            lines.add(
                EnumChatFormatting.GRAY
                    + translate("wcc.preview.tooltip.region_chunks", minChunkX, maxChunkX, minChunkZ, maxChunkZ));
            lines.add(
                EnumChatFormatting.DARK_GRAY
                    + translate("wcc.preview.tooltip.blocks", minBlockX, maxBlockX, minBlockZ, maxBlockZ));
        } else {
            minChunkX = cellX;
            maxChunkX = cellX;
            minChunkZ = cellZ;
            maxChunkZ = cellZ;
            lines.add(EnumChatFormatting.AQUA + translate("wcc.preview.tooltip.chunk", cellX, cellZ));
            lines.add(
                EnumChatFormatting.GRAY + translate(
                    "wcc.preview.tooltip.blocks",
                    cellX * 16,
                    cellX * 16 + 15,
                    cellZ * 16,
                    cellZ * 16 + 15));
        }
        if (cell == null) {
            lines.add(EnumChatFormatting.GRAY + translate("wcc.preview.tooltip.loading"));
            return lines;
        }
        if (cell.isError()) {
            lines.add(EnumChatFormatting.RED + translate("wcc.preview.tooltip.error", cell.error));
            return lines;
        }
        lines.add(
            EnumChatFormatting.GRAY
                + translate("wcc.preview.tooltip.kind", translate(kindLabelKey(cell.dominantKind))));
        lines.add(EnumChatFormatting.YELLOW + biomeSummary(cell));

        if (cell.spansTemperature()) {
            String bandRange = translate("wcc.band." + ClimateBands.temperatureBand(cell.minTemperature)) + " .. "
                + translate("wcc.band." + ClimateBands.temperatureBand(cell.maxTemperature));
            lines.add(
                EnumChatFormatting.GOLD + translate(
                    "wcc.preview.tooltip.temperature_avg",
                    fmt3(cell.avgTemperature),
                    fmt3(cell.minTemperature),
                    fmt3(cell.maxTemperature),
                    bandRange));
        } else {
            lines.add(
                EnumChatFormatting.GOLD + translate(
                    "wcc.preview.tooltip.temperature",
                    fmt3(cell.avgTemperature),
                    translate("wcc.band." + ClimateBands.temperatureBand(cell.avgTemperature))));
        }
        if (cell.spansHumidity()) {
            lines.add(
                EnumChatFormatting.DARK_AQUA + translate(
                    "wcc.preview.tooltip.humidity_avg",
                    fmt3(cell.avgHumidity),
                    fmt3(cell.minHumidity),
                    fmt3(cell.maxHumidity)));
        } else {
            lines.add(EnumChatFormatting.DARK_AQUA + translate("wcc.preview.tooltip.humidity", fmt3(cell.avgHumidity)));
        }
        if (cell.spansHeight()) {
            lines.add(
                EnumChatFormatting.AQUA + translate(
                    "wcc.preview.tooltip.height_avg",
                    fmt1(cell.avgHeight),
                    fmt1(cell.minHeight),
                    fmt1(cell.maxHeight)));
        } else {
            lines.add(EnumChatFormatting.AQUA + translate("wcc.preview.tooltip.height", fmt1(cell.avgHeight)));
        }
        if (cell.avgHeight < cell.seaLevel) {
            float avgDepth = cell.seaLevel - cell.avgHeight;
            float maxDepth = Math.max(avgDepth, cell.seaLevel - cell.minHeight);
            lines.add(
                EnumChatFormatting.DARK_AQUA + translate(
                    "wcc.preview.tooltip.depth",
                    fmt1(avgDepth),
                    fmt1(maxDepth),
                    Integer.toString(cell.seaLevel)));
        }
        List<PreviewStructure> cellStructures = new ArrayList<PreviewStructure>();
        for (PreviewStructure structure : structures) {
            if (structure.getChunkX() >= minChunkX && structure.getChunkX() <= maxChunkX
                && structure.getChunkZ() >= minChunkZ
                && structure.getChunkZ() <= maxChunkZ) {
                cellStructures.add(structure);
            }
        }
        if (!cellStructures.isEmpty()) {
            int shown = Math.min(5, cellStructures.size());
            for (int i = 0; i < shown; i++) {
                PreviewStructure structure = cellStructures.get(i);
                lines.add(
                    EnumChatFormatting.GOLD + translate(
                        "wcc.preview.tooltip.structure",
                        structureName(structure),
                        Integer.valueOf(structure.getChunkX()),
                        Integer.valueOf(structure.getChunkZ()),
                        Integer.valueOf(structure.getBlockX()),
                        Integer.valueOf(structure.getBlockZ())));
            }
            if (cellStructures.size() > shown) {
                lines.add(
                    EnumChatFormatting.GOLD + translate(
                        "wcc.preview.tooltip.structure_more",
                        Integer.valueOf(cellStructures.size() - shown)));
            }
        }
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + translate("wcc.preview.tooltip.samples", Integer.toString(cell.sampleCount), activeProviderLabel));
        if (cell.sampleCount > 1 || cell.spansTemperature() || cell.spansHeight()) {
            lines.add(EnumChatFormatting.DARK_GRAY + translate("wcc.preview.tooltip.aggregate"));
        }
        return lines;
    }

    private static String structureName(PreviewStructure structure) {
        String key = "wcc.preview.struct." + structure.getTypeId();
        String translated = translate(key);
        if (translated == null || translated.equals(key)) {
            return translate("wcc.preview.struct.structure");
        }
        return translated;
    }

    private static String speciesJoin(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(values.get(i));
        }
        return builder.toString();
    }

    private String biomeSummary(PreviewCell cell) {
        if (cell.biomes.isEmpty()) {
            return translate("wcc.preview.tooltip.biome", "Unknown");
        }
        List<String> parts = new ArrayList<String>();
        int limit = Math.min(4, cell.biomes.size());
        for (int i = 0; i < limit; i++) {
            PreviewCell.BiomeShare share = cell.biomes.get(i);
            String name = biomeName(share.biome);
            parts.add(name + " " + Math.round(share.fraction * 100.0F) + "%");
        }
        if (cell.biomes.size() > limit) {
            parts.add("+" + (cell.biomes.size() - limit));
        }
        String joined = speciesJoin(parts);
        if (cell.biomes.size() > 1) {
            return translate("wcc.preview.tooltip.biomes", joined);
        }
        return translate("wcc.preview.tooltip.biome", joined);
    }

    private static String biomeName(net.minecraft.world.biome.BiomeGenBase biome) {
        if (biome == null) {
            return "Unknown";
        }
        if (biome.biomeName != null && !biome.biomeName.isEmpty()) {
            return biome.biomeName;
        }
        return "Biome " + biome.biomeID;
    }

    private static String kindLabelKey(byte kind) {
        switch (kind) {
            case PreviewColumn.KIND_DEEP_OCEAN:
                return "wcc.preview.kind.deep_ocean";
            case PreviewColumn.KIND_OCEAN:
                return "wcc.preview.kind.ocean";
            case PreviewColumn.KIND_COAST:
                return "wcc.preview.kind.coast";
            case PreviewColumn.KIND_LAND:
            default:
                return "wcc.preview.kind.land";
        }
    }

    private static String fmt3(float value) {
        return String.format(Locale.ROOT, "%+.3f", value);
    }

    private static String fmt1(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    private void updateInfoText() {
        if (infoList == null || width <= 0) {
            return;
        }
        List<String> lines = new ArrayList<String>();
        if (chunkMap.isHovering()) {
            lines.addAll(describeCell(hoveredCellX, hoveredCellZ, hoveredIsRegion));
        } else if (hasSelection) {
            lines.addAll(describeCell(selectedCellX, selectedCellZ, selectedIsRegion));
        } else {
            boolean region = chunkMap.isRegionView();
            int cellX = region ? Math.floorDiv(chunkMap.getCenterChunkX(), chunkMap.getRegionSizeChunks())
                : chunkMap.getCenterChunkX();
            int cellZ = region ? Math.floorDiv(chunkMap.getCenterChunkZ(), chunkMap.getRegionSizeChunks())
                : chunkMap.getCenterChunkZ();
            lines.addAll(describeCell(cellX, cellZ, region));
        }
        if (cache != null) {
            int pending = cache.getPendingCount();
            if (pending > 0) {
                lines.add(EnumChatFormatting.YELLOW + translate("wcc.preview.info.pending", Integer.toString(pending)));
            } else {
                lines.add(EnumChatFormatting.GREEN + translate("wcc.preview.info.ready"));
            }
        }
        lines.add(EnumChatFormatting.GRAY + translate("wcc.preview.info.provider", activeProviderLabel));
        int visibleChunksX = Math.max(1, (int) Math.ceil(chunkMap.getVisibleChunkWidth()));
        int visibleChunksZ = Math.max(1, (int) Math.ceil(chunkMap.getVisibleChunkHeight()));
        if (chunkMap.isRegionView()) {
            int regionSize = chunkMap.getRegionSizeChunks();
            int visibleRegionsX = Math.max(1, (int) Math.ceil(visibleChunksX / (double) regionSize));
            int visibleRegionsZ = Math.max(1, (int) Math.ceil(visibleChunksZ / (double) regionSize));
            lines.add(
                EnumChatFormatting.GRAY + translate(
                    "wcc.preview.info.view_regions",
                    Integer.toString(visibleRegionsX),
                    Integer.toString(visibleRegionsZ)));
        } else {
            lines.add(
                EnumChatFormatting.GRAY + translate(
                    "wcc.preview.info.view_chunks",
                    Integer.toString(visibleChunksX),
                    Integer.toString(visibleChunksZ)));
        }
        lines.add(EnumChatFormatting.GRAY + translate("wcc.preview.info.zoom", formatZoom(chunkMap.getZoom())));
        lines.add(EnumChatFormatting.GRAY + translate("wcc.preview.info.seed", Long.toString(activeSeed)));
        if (hasSelection) {
            if (selectedIsRegion) {
                lines.add(
                    EnumChatFormatting.YELLOW
                        + translate("wcc.preview.info.selected_region", selectedCellX, selectedCellZ));
            } else {
                lines.add(
                    EnumChatFormatting.YELLOW
                        + translate("wcc.preview.info.selected_chunk", selectedCellX, selectedCellZ));
            }
        }
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + translate(createWorldMode ? "wcc.preview.info.controls_create" : "wcc.preview.info.controls"));
        setInfoLines(lines);
    }

    private void setInfoLines(List<String> rawLines) {
        int wrapWidth = Math.max(40, infoList.width);
        List<UiComponent> rows = new ArrayList<UiComponent>();
        for (String raw : rawLines) {
            if (raw == null) {
                continue;
            }
            if (raw.isEmpty()) {
                UiText blank = new UiText("");
                blank.height = 10;
                blank.width = wrapWidth;
                rows.add(blank);
                continue;
            }
            List<String> wrapped = fontRendererObj.listFormattedStringToWidth(raw, wrapWidth);
            for (String line : wrapped) {
                UiText text = new UiText(line).setShadow(true)
                    .setColor(UiTheme.TEXT)
                    .setTrimWidth(wrapWidth);
                text.width = wrapWidth;
                text.height = 10;
                rows.add(text);
            }
        }
        infoList.setChildren(rows);
    }

    private static String formatZoom(float zoom) {
        String text = String.format(Locale.ROOT, "%.4f", zoom);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private void syncView() {
        int newCenterX = chunkMap.getCenterChunkX();
        int newCenterZ = chunkMap.getCenterChunkZ();
        boolean moved = newCenterX != centerChunkX || newCenterZ != centerChunkZ;
        centerChunkX = newCenterX;
        centerChunkZ = newCenterZ;
        if (cache != null && moved && cache.getPendingCount() > 512) {
            cache.clearPending();
            chunkMap.invalidate();
        }
        updateBreadcrumb();
        ensureStructures();
        updateInfoText();
    }

    private void zoomAt(int steps, int mouseX, int mouseY) {
        if (chunkMap.zoomBy(steps, mouseX, mouseY)) {
            syncView();
        }
    }

    private void zoomCentered(int steps) {
        if (chunkMap.zoomBy(steps)) {
            syncView();
        }
    }

    private void pan(int directionX, int directionZ) {
        double stepX = Math.max(1.0D, Math.round(chunkMap.getVisibleChunkWidth() / 8.0D));
        double stepZ = Math.max(1.0D, Math.round(chunkMap.getVisibleChunkHeight() / 8.0D));
        chunkMap.panChunks(directionX * stepX, directionZ * stepZ);
        syncView();
    }

    @Override
    public void updateScreen() {
        seedField.tick();
        infoList.tick();
        chunkMap.tick();
        applyPendingStructureResult();
        boolean hoverNow = chunkMap.isHovering();
        if (hoverNow != lastHoverState) {
            lastHoverState = hoverNow;
            updateInfoText();
        }
        if (cache != null) {
            if (cache.consumeDirty()) {
                dataRefreshPending = true;
            }
            long now = System.currentTimeMillis();
            if (dataRefreshPending
                && (cache.getPendingCount() == 0 || now - lastDataRefreshMs >= REFRESH_INTERVAL_MS)) {
                dataRefreshPending = false;
                lastDataRefreshMs = now;
                chunkMap.invalidate();
                updateInfoText();
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        background.render(mouseX, mouseY);
        breadcrumb.render(mouseX, mouseY);
        leftPanel.render(mouseX, mouseY);
        zoomOutButton.render(mouseX, mouseY);
        zoomInButton.render(mouseX, mouseY);
        centerButton.render(mouseX, mouseY);
        closeButton.render(mouseX, mouseY);
        chunkMap.render(mouseX, mouseY);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (createWorldMode && !seedField.contains(mouseX, mouseY)) {
            seedField.setFocused(false);
        }
        if (chunkMap.mouseClicked(mouseX, mouseY, mouseButton)) {
            return;
        }
        if (leftPanel.mouseClicked(mouseX, mouseY, mouseButton)) {
            return;
        }
        if (zoomOutButton.mouseClicked(mouseX, mouseY, mouseButton)
            || zoomInButton.mouseClicked(mouseX, mouseY, mouseButton)
            || centerButton.mouseClicked(mouseX, mouseY, mouseButton)
            || closeButton.mouseClicked(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        leftPanel.mouseReleased(mouseX, mouseY, button);
        zoomOutButton.mouseReleased(mouseX, mouseY, button);
        zoomInButton.mouseReleased(mouseX, mouseY, button);
        centerButton.mouseReleased(mouseX, mouseY, button);
        closeButton.mouseReleased(mouseX, mouseY, button);
        chunkMap.mouseReleased(mouseX, mouseY, button);
        super.mouseMovedOrUp(mouseX, mouseY, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (infoList.contains(mouseX, mouseY)) {
            infoList.mouseScrolled(wheel > 0 ? 1 : -1);
            return;
        }
        if (chunkMap.contains(mouseX, mouseY)) {
            zoomAt(Integer.signum(wheel), mouseX, mouseY);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (chunkMap.closeContextMenu()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                return;
            }
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (createWorldMode && seedField.isFocused()) {
                seedField.setFocused(false);
                return;
            }
            closeScreen();
            return;
        }
        if (createWorldMode && seedField.isFocused()
            && keyCode != Keyboard.KEY_RETURN
            && keyCode != Keyboard.KEY_NUMPADENTER) {
            seedField.keyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            if (createWorldMode) {
                regenerateFromSeed();
                return;
            }
        }
        switch (keyCode) {
            case Keyboard.KEY_LEFT:
            case Keyboard.KEY_A:
                pan(-1, 0);
                return;
            case Keyboard.KEY_RIGHT:
            case Keyboard.KEY_D:
                pan(1, 0);
                return;
            case Keyboard.KEY_UP:
            case Keyboard.KEY_W:
                pan(0, -1);
                return;
            case Keyboard.KEY_DOWN:
            case Keyboard.KEY_S:
                pan(0, 1);
                return;
            case Keyboard.KEY_EQUALS:
            case Keyboard.KEY_ADD:
                zoomCentered(1);
                return;
            case Keyboard.KEY_MINUS:
            case Keyboard.KEY_SUBTRACT:
                zoomCentered(-1);
                return;
            default:
                break;
        }
    }

    private static String translate(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String translate(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }
}
