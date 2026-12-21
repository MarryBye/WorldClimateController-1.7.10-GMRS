package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.marrybye.mbui.ui.UiBackground;
import com.marrybye.mbui.ui.UiBreadcrumb;
import com.marrybye.mbui.ui.UiButton;
import com.marrybye.mbui.ui.UiCheckbox;
import com.marrybye.mbui.ui.UiChunkMap;
import com.marrybye.mbui.ui.UiComponent;
import com.marrybye.mbui.ui.UiContextMenu;
import com.marrybye.mbui.ui.UiIcons;
import com.marrybye.mbui.ui.UiPanel;
import com.marrybye.mbui.ui.UiRect;
import com.marrybye.mbui.ui.UiScrollList;
import com.marrybye.mbui.ui.UiText;
import com.marrybye.mbui.ui.UiTextButton;
import com.marrybye.mbui.ui.UiTextField;
import com.marrybye.mbui.ui.UiTheme;
import com.marrybye.mbui.ui.UiToggle;
import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.api.ClimateBands;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.api.PreviewDataProvider;
import com.marrybye.worldclimatecontroller.api.PreviewDataSource;
import com.marrybye.worldclimatecontroller.api.PreviewRegistry;
import com.marrybye.worldclimatecontroller.api.PreviewRequest;
import com.marrybye.worldclimatecontroller.api.PreviewStructure;
import com.marrybye.worldclimatecontroller.api.PreviewStructureSource;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.preview.WccPreviewSource;
import com.marrybye.worldclimatecontroller.common.world.RuntimeFactory;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;
import com.marrybye.worldclimatecontroller.core.ClimateParams;
import com.marrybye.worldclimatecontroller.network.PacketClimateTeleport;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

/**
 * Shared WCC preview screen opened by {@code /wcc_preview} and from the RWG create-world button. It has two separate
 * views: the world map (normal terrain raster, region selection grid, no structure markers, region info lists the
 * structures present) and the region map (one 8x8 chunk region with the chunk grid, structure markers and chunk
 * selection). Single click selects a region/chunk and shows concise info in the left panel; double-clicking a region
 * opens its region map. Right-click provides Copy coordinates and Teleport. A flag on MBUI's {@link UiChunkMap} keeps
 * hover tooltips disabled here.
 */
public class GuiWccPreview extends GuiScreen {

    private enum PreviewView {
        WORLD,
        REGION
    }

    private static final int REGION_SIZE_CHUNKS = 8;
    private static final float WORLD_MIN_ZOOM = 0.125F;
    private static final float WORLD_MAX_ZOOM = 32.0F;
    private static final float WORLD_DEFAULT_ZOOM = 2.0F;
    private static final int MAX_RASTER_SAMPLES = 32768;
    private static final long WORLD_RASTER_TAG = 0L;
    private static final String[] STRUCTURE_TYPES = { "monument", "shipwreck", "ocean_ruins", "village", "scattered" };

    private static final class StructureScanResult {

        final int token;
        final long key;
        final List<PreviewStructure> structures;

        StructureScanResult(int token, long key, List<PreviewStructure> structures) {
            this.token = token;
            this.key = key;
            this.structures = structures;
        }
    }

    private final boolean createWorldMode;
    private final boolean canTeleport;
    private final GuiScreen parent;
    private final String providerId;
    private final String contextToken;
    private final PreviewSeedBridge seedBridge;
    private final WorldSyncInfo worldInfo;

    private String seedText;
    private long activeSeed;
    private String activeProviderLabel = "wcc";

    private PreviewView view = PreviewView.WORLD;
    private PreviewStructureSource structureSource;
    private PreviewEngine engine;
    private long dataSeed = Long.MIN_VALUE;
    private PreviewMode mode = PreviewMode.RELIEF;
    private boolean structureSourceAvailable;

    private double worldCenterX;
    private double worldCenterZ;
    private float worldZoom = WORLD_DEFAULT_ZOOM;
    private int regionX;
    private int regionZ;
    private int selectedRegionX;
    private int selectedRegionZ;
    private int selectedChunkX;
    private int selectedChunkZ;

    private boolean showStructures = true;
    private final Map<String, Boolean> structureFilters = defaultStructureFilters();
    private final Map<Long, List<PreviewStructure>> structureRegionCache = new HashMap<Long, List<PreviewStructure>>();
    private final Object structureLock = new Object();
    private int structureScanToken;
    private Thread structureScanThread;
    private boolean structureScanning;
    private int structureScanRegionX;
    private int structureScanRegionZ;
    private long currentStructureKey = Long.MIN_VALUE;
    private List<PreviewStructure> currentStructures = Collections.emptyList();
    private boolean currentStructuresReady;
    private List<UiChunkMap.Marker> structureMarkers = Collections.emptyList();
    private volatile StructureScanResult pendingStructureResult;

    private boolean mapConfigured;
    private boolean seedFieldReady;
    private long lastRasterProgress = -2L;
    private int mapAreaX;
    private int mapAreaY;
    private int mapAreaWidth;
    private int mapAreaHeight;

    private final UiBackground background = new UiBackground();
    private final UiBreadcrumb breadcrumb = new UiBreadcrumb();
    private final UiPanel leftPanel = new UiPanel();
    private final UiChunkMap chunkMap = new UiChunkMap();
    private final UiRect generatingOverlay = new UiRect(UiTheme.OVERLAY);
    private final UiText generatingText = new UiText("").setCentered(true)
        .setShadow(true)
        .setColor(UiTheme.TEXT);
    private final UiTextField seedField = new UiTextField();
    private final UiText seedLabel = new UiText("").setShadow(true)
        .setColor(UiTheme.TEXT_MUTED);
    private final UiScrollList infoList = new UiScrollList().setRowHeight(10);
    private final List<UiTextButton> modeButtons = new ArrayList<UiTextButton>();
    private final UiText structuresLabel = new UiText("").setShadow(true)
        .setColor(UiTheme.TEXT);
    private final UiToggle structuresToggle = new UiToggle(true);
    private final List<UiCheckbox> structureCheckboxes = new ArrayList<UiCheckbox>();
    private final UiButton randomSeedButton = new UiButton("").setIcon(UiIcons.REFRESH);
    private final UiButton generateSeedButton = new UiButton("").setIcon(UiIcons.CHECK);
    private final UiButton zoomOutButton = new UiButton("").setIcon(UiIcons.REMOVE);
    private final UiButton zoomInButton = new UiButton("").setIcon(UiIcons.ADD);
    private final UiButton centerButton = new UiButton("").setIcon(UiIcons.PLACE);
    private final UiButton backButton = new UiButton("").setIcon(UiIcons.ARROW_LEFT);
    private final UiButton closeButton = new UiButton("").setIcon(UiIcons.CROSS);

    private static Map<String, Boolean> defaultStructureFilters() {
        Map<String, Boolean> filters = new LinkedHashMap<String, Boolean>();
        for (String type : STRUCTURE_TYPES) {
            filters.put(type, Boolean.TRUE);
        }
        return filters;
    }

    /** Legacy in-game preview constructor; uses default new-world WCC parameters when no snapshot is available. */
    public GuiWccPreview(long seed, int centerChunkX, int centerChunkZ, boolean canTeleport, String providerId,
        String contextToken) {
        this(seed, centerChunkX, centerChunkZ, canTeleport, providerId, contextToken, null);
    }

    /** In-game preview opened by {@code /wcc_preview}, carrying the server-synchronized world snapshot. */
    public GuiWccPreview(long seed, int centerChunkX, int centerChunkZ, boolean canTeleport, String providerId,
        String contextToken, WorldSyncInfo worldInfo) {
        this.createWorldMode = false;
        this.canTeleport = canTeleport;
        this.parent = null;
        this.providerId = providerId == null ? "" : providerId;
        this.contextToken = contextToken == null ? "" : contextToken;
        this.seedBridge = null;
        long effectiveSeed = worldInfo != null ? worldInfo.getSeed() : seed;
        this.worldInfo = worldInfo != null ? worldInfo : syntheticWorldInfo(effectiveSeed);
        this.seedText = Long.toString(effectiveSeed);
        this.activeSeed = effectiveSeed;
        this.worldCenterX = centerChunkX + 0.5D;
        this.worldCenterZ = centerChunkZ + 0.5D;
        this.regionX = Math.floorDiv(centerChunkX, REGION_SIZE_CHUNKS);
        this.regionZ = Math.floorDiv(centerChunkZ, REGION_SIZE_CHUNKS);
        this.selectedRegionX = regionX;
        this.selectedRegionZ = regionZ;
        this.selectedChunkX = regionX * REGION_SIZE_CHUNKS + REGION_SIZE_CHUNKS / 2;
        this.selectedChunkZ = regionZ * REGION_SIZE_CHUNKS + REGION_SIZE_CHUNKS / 2;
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
        this.worldInfo = null;
        this.seedText = seedText == null ? "" : seedText;
        this.activeSeed = parseSeed(this.seedText);
        this.worldCenterX = 0.5D;
        this.worldCenterZ = 0.5D;
        this.regionX = 0;
        this.regionZ = 0;
        this.selectedRegionX = 0;
        this.selectedRegionZ = 0;
        this.selectedChunkX = REGION_SIZE_CHUNKS / 2;
        this.selectedChunkZ = REGION_SIZE_CHUNKS / 2;
    }

    private static WorldSyncInfo syntheticWorldInfo(long seed) {
        int variation = Math.max(0, Math.min(100, Config.climateVariation));
        int regionSize = Math.max(100, Math.min(4000, Config.biomeRegionSize));
        return new WorldSyncInfo(
            seed,
            "default",
            GeneratorMode.WRAP,
            ClimateParams.CURRENT_ALGORITHM_VERSION,
            variation,
            regionSize,
            "",
            "preview-synthetic",
            false);
    }

    private WorldSyncInfo currentWorldInfo() {
        if (worldInfo != null) {
            return worldInfo;
        }
        return syntheticWorldInfo(activeSeed);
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
        mapAreaX = margin + leftWidth + mapGap;
        mapAreaY = top;
        mapAreaWidth = Math.max(80, width - margin - mapAreaX);
        mapAreaHeight = Math.max(80, height - bottom - mapAreaY);

        background.x = 0;
        background.y = 0;
        background.width = width;
        background.height = height;

        leftPanel.x = margin;
        leftPanel.y = top;
        leftPanel.width = leftWidth;
        leftPanel.height = Math.max(80, height - bottom - top);
        leftPanel.setClip(true);

        if (!mapConfigured) {
            chunkMap.setRegionSizeChunks(REGION_SIZE_CHUNKS)
                .setZoomLimits(WORLD_MIN_ZOOM, WORLD_MAX_ZOOM)
                .setZoom(WORLD_DEFAULT_ZOOM)
                .setDrawGrid(true)
                .setDrawTooltip(false)
                .setDrawHoverHighlight(false)
                .setRegionView(true)
                .setRasterLayerProvider(new UiChunkMap.RasterLayerProvider() {

                    @Override
                    public UiChunkMap.RasterLayer getRasterLayer() {
                        return visibleRasterLayer();
                    }
                })
                .setCellClickListener(new UiChunkMap.CellActivationListener() {

                    @Override
                    public void onCell(int cellX, int cellZ, boolean region, int button) {
                        onMapClick(cellX, cellZ);
                    }
                })
                .setCellDoubleClickListener(new UiChunkMap.CellDoubleClickListener() {

                    @Override
                    public void onDoubleClick(int cellX, int cellZ, boolean region) {
                        onMapDoubleClick(cellX, cellZ, region);
                    }
                })
                .setCellContextMenuProvider(new UiChunkMap.CellContextMenuProvider() {

                    @Override
                    public List<UiContextMenu.Item> itemsAt(int cellX, int cellZ, boolean region) {
                        return contextMenuItems(cellX, cellZ, region);
                    }
                })
                .setMarkerProvider(new UiChunkMap.MarkerProvider() {

                    @Override
                    public List<UiChunkMap.Marker> markers() {
                        return structureMarkers;
                    }
                });
            chunkMap.setViewCenter(worldCenterX, worldCenterZ);
            chunkMap.setZoom(worldZoom);
            mapConfigured = true;
        }
        layoutMapArea();
        if (view == PreviewView.WORLD) {
            chunkMap.setRegionView(true);
            chunkMap.setZoomLimits(WORLD_MIN_ZOOM, WORLD_MAX_ZOOM);
            chunkMap.setZoom(worldZoom);
            chunkMap.setViewCenter(worldCenterX, worldCenterZ);
        } else {
            applyRegionCamera();
        }

        layoutSeedControls();

        modeButtons.clear();
        for (PreviewMode current : PreviewMode.values()) {
            final PreviewMode selectedMode = current;
            UiTextButton button = new UiTextButton(translate(current.labelKey)).setIcon(current.icon)
                .setSelected(mode == current)
                .setOnPress(() -> setMode(selectedMode));
            modeButtons.add(button);
        }

        structuresToggle.setValue(showStructures);
        structuresToggle.setOnChange(value -> setShowStructures(value.booleanValue()));
        structuresLabel.setText(translate("wcc.preview.structures"));
        structureCheckboxes.clear();
        for (String structureType : STRUCTURE_TYPES) {
            final String typeId = structureType;
            structureCheckboxes.add(
                new UiCheckbox(translate("wcc.preview.struct." + typeId)).setChecked(isStructureTypeEnabled(typeId))
                    .setOnChange(checked -> setStructureTypeEnabled(typeId, checked.booleanValue())));
        }

        ensureData();
        updateSelectionHighlight();
        layoutLeftPanel();

        breadcrumb.x = margin;
        breadcrumb.y = 8;
        breadcrumb.width = Math.max(1, width - margin * 2);
        breadcrumb.height = 12;
        layoutBottomButtons();
        ensureSelectedRegionStructures();
        updateBreadcrumb();
        updateInfoText();
        updateRasterRequest();
    }

    private void layoutSeedControls() {
        if (!createWorldMode) {
            seedLabel.visible = false;
            seedField.visible = false;
            randomSeedButton.visible = false;
            generateSeedButton.visible = false;
            return;
        }
        seedLabel.visible = true;
        seedLabel.enabled = true;
        seedLabel.setText(translate("wcc.preview.seed"));
        seedField.visible = true;
        seedField.enabled = true;
        if (!seedFieldReady) {
            seedField.setText(seedText);
            seedField.setMaxLength(32);
            seedFieldReady = true;
        }
        randomSeedButton.visible = true;
        randomSeedButton.enabled = true;
        randomSeedButton.setLabel(translate("wcc.preview.seed.random"));
        randomSeedButton.setOnPress(() -> randomizeSeed());
        generateSeedButton.visible = true;
        generateSeedButton.enabled = true;
        generateSeedButton.setLabel(translate("wcc.preview.seed.generate"));
        generateSeedButton.setOnPress(() -> regenerateFromSeed());
    }

    private void layoutLeftPanel() {
        if (leftPanel.width <= 0) {
            return;
        }
        leftPanel.clearChildren();
        int contentX = leftPanel.contentX();
        int contentY = leftPanel.contentY();
        int contentWidth = leftPanel.contentWidth();
        int contentBottom = leftPanel.y + leftPanel.height - UiTheme.PANEL_PADDING;
        int cursorY = contentY;

        if (createWorldMode) {
            seedLabel.x = contentX;
            seedLabel.y = cursorY;
            seedLabel.width = contentWidth;
            cursorY += 11;

            seedField.x = contentX;
            seedField.y = cursorY;
            seedField.width = contentWidth;
            seedField.height = UiTheme.TEXT_FIELD_HEIGHT;
            cursorY += seedField.height + 4;

            randomSeedButton.x = contentX;
            randomSeedButton.y = cursorY;
            randomSeedButton.width = contentWidth;
            randomSeedButton.height = UiTheme.BUTTON_HEIGHT;
            cursorY += UiTheme.BUTTON_HEIGHT + 4;

            generateSeedButton.x = contentX;
            generateSeedButton.y = cursorY;
            generateSeedButton.width = contentWidth;
            generateSeedButton.height = UiTheme.BUTTON_HEIGHT;
            cursorY += UiTheme.BUTTON_HEIGHT + 6;

            leftPanel.add(seedLabel);
            leftPanel.add(seedField);
            leftPanel.add(randomSeedButton);
            leftPanel.add(generateSeedButton);
        }

        for (UiTextButton button : modeButtons) {
            button.x = contentX;
            button.y = cursorY;
            button.width = contentWidth;
            button.height = 18;
            button.visible = true;
            button.enabled = true;
            leftPanel.add(button);
            cursorY += 19;
        }
        cursorY += 2;

        if (structureSourceAvailable) {
            structuresLabel.visible = true;
            structuresLabel.enabled = true;
            structuresLabel.x = contentX;
            structuresLabel.y = cursorY + 3;
            structuresLabel.width = Math.max(10, contentWidth - 50);
            structuresLabel.height = 10;
            leftPanel.add(structuresLabel);

            structuresToggle.visible = true;
            structuresToggle.enabled = true;
            structuresToggle.width = 46;
            structuresToggle.height = 14;
            structuresToggle.x = contentX + contentWidth - structuresToggle.width;
            structuresToggle.y = cursorY;
            structuresToggle.setValue(showStructures);
            leftPanel.add(structuresToggle);
            cursorY += 16;

            if (showStructures) {
                for (UiCheckbox checkbox : structureCheckboxes) {
                    checkbox.visible = true;
                    checkbox.enabled = true;
                    checkbox.x = contentX;
                    checkbox.y = cursorY;
                    checkbox.width = contentWidth;
                    checkbox.height = 12;
                    leftPanel.add(checkbox);
                    cursorY += 12;
                }
                cursorY += 2;
            } else {
                for (UiCheckbox checkbox : structureCheckboxes) {
                    checkbox.visible = false;
                }
            }
        } else {
            structuresLabel.visible = false;
            structuresToggle.visible = false;
            for (UiCheckbox checkbox : structureCheckboxes) {
                checkbox.visible = false;
            }
        }

        infoList.x = contentX;
        infoList.y = cursorY;
        infoList.width = contentWidth;
        infoList.height = Math.max(10, contentBottom - cursorY);
        infoList.visible = true;
        infoList.enabled = true;
        leftPanel.add(infoList);
    }

    private void layoutBottomButtons() {
        int margin = UiTheme.MARGIN;
        int buttonY = height - 26;
        int gap = 4;

        closeButton.height = UiTheme.BUTTON_HEIGHT;
        closeButton.setLabel(translate(createWorldMode ? "wcc.preview.apply_back" : "wcc.preview.close"));
        closeButton.setOnPress(() -> closeScreen());
        closeButton.width = Math.max(60, closeButton.preferredWidth());
        closeButton.x = width - margin - closeButton.width;
        closeButton.y = buttonY;
        closeButton.visible = true;
        closeButton.enabled = true;

        centerButton.height = UiTheme.BUTTON_HEIGHT;
        centerButton.setLabel(translate("wcc.preview.center"));
        centerButton.setOnPress(() -> recenterToPlayer());
        centerButton.width = Math.max(60, centerButton.preferredWidth());
        centerButton.visible = view == PreviewView.WORLD && !createWorldMode;
        centerButton.enabled = centerButton.visible;
        centerButton.x = closeButton.x - gap - centerButton.width;
        centerButton.y = buttonY;

        backButton.height = UiTheme.BUTTON_HEIGHT;
        backButton.setLabel(translate("wcc.preview.back_world"));
        backButton.setOnPress(() -> showWorldMap());
        backButton.width = Math.max(60, backButton.preferredWidth());
        backButton.visible = view == PreviewView.REGION;
        backButton.enabled = backButton.visible;
        backButton.x = margin;
        backButton.y = buttonY;

        zoomOutButton.height = UiTheme.BUTTON_HEIGHT;
        zoomOutButton.setLabel(translate("wcc.preview.zoom_out"));
        zoomOutButton.setOnPress(() -> zoomCentered(-1));
        zoomOutButton.width = Math.max(20, zoomOutButton.preferredWidth());
        zoomOutButton.x = margin;
        zoomOutButton.y = buttonY;
        zoomOutButton.visible = view == PreviewView.WORLD;
        zoomOutButton.enabled = view == PreviewView.WORLD;

        zoomInButton.height = UiTheme.BUTTON_HEIGHT;
        zoomInButton.setLabel(translate("wcc.preview.zoom_in"));
        zoomInButton.setOnPress(() -> zoomCentered(1));
        zoomInButton.width = Math.max(20, zoomInButton.preferredWidth());
        zoomInButton.x = zoomOutButton.x + zoomOutButton.width + gap;
        zoomInButton.y = buttonY;
        zoomInButton.visible = view == PreviewView.WORLD;
        zoomInButton.enabled = view == PreviewView.WORLD;
    }

    private void closeData() {
        cancelStructureScan();
        if (engine != null) {
            engine.close();
            engine = null;
        }
        structureSource = null;
        structureSourceAvailable = false;
        dataSeed = Long.MIN_VALUE;
        structureRegionCache.clear();
        currentStructureKey = Long.MIN_VALUE;
        currentStructures = Collections.emptyList();
        currentStructuresReady = false;
        structureMarkers = Collections.emptyList();
    }

    private void ensureData() {
        if (engine != null && dataSeed == activeSeed) {
            return;
        }
        closeData();
        WorldSyncInfo info = currentWorldInfo();
        PreviewDataProvider provider = providerId.isEmpty() ? null : PreviewRegistry.get(providerId);
        PreviewDataSource created = null;
        activeProviderLabel = "wcc";
        if (provider != null) {
            try {
                created = provider
                    .createDataSource(new PreviewRequest(activeSeed, provider.getId(), contextToken, info));
                if (created != null) {
                    activeProviderLabel = provider.getId();
                }
            } catch (Throwable throwable) {
                WorldClimateController.LOG.warn(
                    "Failed to create preview source for provider {}; using WCC real-layer preview",
                    providerId,
                    throwable);
                created = null;
            }
        }
        if (created == null) {
            try {
                created = new WccPreviewSource(info, RuntimeFactory.buildCatalog(Config.getConfigDir()));
                activeProviderLabel = "wcc";
            } catch (Throwable throwable) {
                WorldClimateController.LOG.error("Could not create WCC preview source", throwable);
                return;
            }
        }
        structureSource = created instanceof PreviewStructureSource ? (PreviewStructureSource) created : null;
        structureSourceAvailable = structureSource != null;
        engine = new PreviewEngine(info, created, REGION_SIZE_CHUNKS);
        dataSeed = activeSeed;
        lastRasterProgress = -2L;
    }

    private void rebuildData() {
        closeData();
        ensureData();
        if (leftPanel.width > 20) {
            layoutLeftPanel();
        }
        ensureSelectedRegionStructures();
        updateBreadcrumb();
        updateInfoText();
        updateRasterRequest();
    }

    private UiChunkMap.RasterLayer visibleRasterLayer() {
        if (engine == null) {
            return null;
        }
        UiChunkMap.RasterLayer layer = engine.getReadyRaster();
        if (layer == null || engine.getReadyRasterGroupTag() != currentRasterGroupTag()) {
            return null;
        }
        return layer;
    }

    private long currentRasterGroupTag() {
        if (view == PreviewView.WORLD) {
            return WORLD_RASTER_TAG;
        }
        return regionTag(regionX, regionZ);
    }

    private static long regionTag(int regionX, int regionZ) {
        return 0x8000000000000000L | ((long) regionX & 0xFFFFFFFFL) << 32 | (long) regionZ & 0xFFFFFFFFL;
    }

    private static long regionKey(int regionX, int regionZ) {
        return ((long) regionX << 32) | (regionZ & 0xFFFFFFFFL);
    }

    private PreviewEngine.RasterSpec buildRasterSpec() {
        if (engine == null || mapAreaWidth <= 0 || mapAreaHeight <= 0) {
            return null;
        }
        if (view == PreviewView.WORLD) {
            double left = chunkMap.getViewLeftChunkX();
            double right = chunkMap.getViewRightChunkX();
            double top = chunkMap.getViewTopChunkZ();
            double bottom = chunkMap.getViewBottomChunkZ();
            if (!(right > left) || !(bottom > top)) {
                return null;
            }
            double scale = Math.sqrt(MAX_RASTER_SAMPLES / (mapAreaWidth * (double) mapAreaHeight));
            int rasterWidth = Math.max(32, (int) Math.round(mapAreaWidth * scale));
            int rasterHeight = Math.max(32, (int) Math.round(mapAreaHeight * scale));
            while ((long) rasterWidth * rasterHeight > MAX_RASTER_SAMPLES) {
                if (rasterWidth >= rasterHeight && rasterWidth > 32) {
                    rasterWidth--;
                } else if (rasterHeight > 32) {
                    rasterHeight--;
                } else {
                    break;
                }
            }
            return new PreviewEngine.RasterSpec(
                WORLD_RASTER_TAG,
                mode,
                rasterWidth,
                rasterHeight,
                left,
                top,
                right,
                bottom);
        }
        int resolution = (int) Math.floor(Math.sqrt(MAX_RASTER_SAMPLES));
        double minChunkX = regionX * (double) REGION_SIZE_CHUNKS;
        double minChunkZ = regionZ * (double) REGION_SIZE_CHUNKS;
        return new PreviewEngine.RasterSpec(
            regionTag(regionX, regionZ),
            mode,
            resolution,
            resolution,
            minChunkX,
            minChunkZ,
            minChunkX + REGION_SIZE_CHUNKS,
            minChunkZ + REGION_SIZE_CHUNKS);
    }

    private void updateRasterRequest() {
        if (engine != null) {
            engine.requestRaster(buildRasterSpec());
        }
    }

    private void layoutMapArea() {
        if (view == PreviewView.WORLD) {
            chunkMap.x = mapAreaX;
            chunkMap.y = mapAreaY;
            chunkMap.width = mapAreaWidth;
            chunkMap.height = mapAreaHeight;
            return;
        }
        int fit = Math.max(32, Math.min(mapAreaWidth, mapAreaHeight));
        chunkMap.x = mapAreaX + (mapAreaWidth - fit) / 2;
        chunkMap.y = mapAreaY + (mapAreaHeight - fit) / 2;
        chunkMap.width = fit;
        chunkMap.height = fit;
    }

    private void applyRegionCamera() {
        double fit = Math.max(32.0D, chunkMap.width);
        float zoom = (float) (fit / REGION_SIZE_CHUNKS);
        double centerX = regionX * (double) REGION_SIZE_CHUNKS + REGION_SIZE_CHUNKS / 2.0D;
        double centerZ = regionZ * (double) REGION_SIZE_CHUNKS + REGION_SIZE_CHUNKS / 2.0D;
        chunkMap.setRegionView(false);
        chunkMap.setZoomLimits(zoom, zoom);
        chunkMap.setZoom(zoom);
        chunkMap.setViewCenter(centerX, centerZ);
    }

    private void syncWorldCameraFromMap() {
        worldCenterX = chunkMap.getViewCenterChunkX();
        worldCenterZ = chunkMap.getViewCenterChunkZ();
        worldZoom = chunkMap.getZoom();
    }

    private void updateSelectionHighlight() {
        if (view == PreviewView.WORLD) {
            chunkMap.setSelectedCell(selectedRegionX, selectedRegionZ, true);
        } else {
            chunkMap.setSelectedCell(selectedChunkX, selectedChunkZ, false);
        }
    }

    private void onMapClick(int cellX, int cellZ) {
        if (view == PreviewView.WORLD) {
            boolean changed = selectedRegionX != cellX || selectedRegionZ != cellZ;
            selectedRegionX = cellX;
            selectedRegionZ = cellZ;
            chunkMap.setSelectedCell(cellX, cellZ, true);
            if (changed) {
                ensureSelectedRegionStructures();
            }
            updateInfoText();
        } else {
            selectedChunkX = cellX;
            selectedChunkZ = cellZ;
            chunkMap.setSelectedCell(cellX, cellZ, false);
            updateInfoText();
        }
    }

    private void onMapDoubleClick(int cellX, int cellZ, boolean region) {
        if (view == PreviewView.WORLD && region) {
            enterRegion(cellX, cellZ);
        }
    }

    private void enterRegion(int newRegionX, int newRegionZ) {
        if (view == PreviewView.REGION) {
            return;
        }
        syncWorldCameraFromMap();
        regionX = newRegionX;
        regionZ = newRegionZ;
        selectedRegionX = newRegionX;
        selectedRegionZ = newRegionZ;
        view = PreviewView.REGION;
        selectedChunkX = regionX * REGION_SIZE_CHUNKS + REGION_SIZE_CHUNKS / 2;
        selectedChunkZ = regionZ * REGION_SIZE_CHUNKS + REGION_SIZE_CHUNKS / 2;
        chunkMap.closeContextMenu();
        layoutMapArea();
        applyRegionCamera();
        updateSelectionHighlight();
        layoutBottomButtons();
        ensureSelectedRegionStructures();
        updateBreadcrumb();
        updateInfoText();
        updateRasterRequest();
    }

    private void showWorldMap() {
        if (view == PreviewView.WORLD) {
            return;
        }
        view = PreviewView.WORLD;
        selectedRegionX = regionX;
        selectedRegionZ = regionZ;
        chunkMap.closeContextMenu();
        layoutMapArea();
        chunkMap.setRegionView(true);
        chunkMap.setZoomLimits(WORLD_MIN_ZOOM, WORLD_MAX_ZOOM);
        chunkMap.setZoom(worldZoom);
        chunkMap.setViewCenter(worldCenterX, worldCenterZ);
        syncWorldCameraFromMap();
        updateSelectionHighlight();
        layoutBottomButtons();
        ensureSelectedRegionStructures();
        updateBreadcrumb();
        updateInfoText();
        updateRasterRequest();
    }

    private void applyPendingStructureResult() {
        StructureScanResult pending = pendingStructureResult;
        if (pending == null) {
            return;
        }
        pendingStructureResult = null;
        synchronized (structureLock) {
            if (pending.token != structureScanToken) {
                return;
            }
        }
        structureScanning = false;
        structureScanThread = null;
        structureRegionCache.put(pending.key, pending.structures);
        if (showStructures && structureSource != null
            && pending.key == regionKey(targetStructureRegionX(), targetStructureRegionZ())) {
            currentStructureKey = pending.key;
            currentStructures = pending.structures;
            currentStructuresReady = true;
            rebuildStructureMarkers();
            updateInfoText();
        }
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

    private int targetStructureRegionX() {
        return view == PreviewView.REGION ? regionX : selectedRegionX;
    }

    private int targetStructureRegionZ() {
        return view == PreviewView.REGION ? regionZ : selectedRegionZ;
    }

    private void ensureSelectedRegionStructures() {
        int targetRegionX = targetStructureRegionX();
        int targetRegionZ = targetStructureRegionZ();
        long targetKey = regionKey(targetRegionX, targetRegionZ);
        if (!showStructures || structureSource == null) {
            cancelStructureScan();
            currentStructureKey = targetKey;
            currentStructures = Collections.emptyList();
            currentStructuresReady = false;
            rebuildStructureMarkers();
            return;
        }
        List<PreviewStructure> cached = structureRegionCache.get(targetKey);
        if (cached != null) {
            if (structureScanning && (structureScanRegionX != targetRegionX || structureScanRegionZ != targetRegionZ)) {
                cancelStructureScan();
            }
            currentStructureKey = targetKey;
            currentStructures = cached;
            currentStructuresReady = true;
            rebuildStructureMarkers();
            return;
        }
        if (structureScanning && structureScanRegionX == targetRegionX && structureScanRegionZ == targetRegionZ) {
            return;
        }
        cancelStructureScan();
        currentStructureKey = targetKey;
        currentStructures = Collections.emptyList();
        currentStructuresReady = false;
        rebuildStructureMarkers();

        final PreviewStructureSource scanSource = structureSource;
        final int token;
        synchronized (structureLock) {
            token = ++structureScanToken;
        }
        structureScanning = true;
        structureScanRegionX = targetRegionX;
        structureScanRegionZ = targetRegionZ;
        final int minChunkX = targetRegionX * REGION_SIZE_CHUNKS;
        final int minChunkZ = targetRegionZ * REGION_SIZE_CHUNKS;
        final int maxChunkX = minChunkX + REGION_SIZE_CHUNKS - 1;
        final int maxChunkZ = minChunkZ + REGION_SIZE_CHUNKS - 1;
        Thread thread = new Thread(new Runnable() {

            @Override
            public void run() {
                List<PreviewStructure> found;
                try {
                    found = scanSource.scanStructures(minChunkX, minChunkZ, maxChunkX, maxChunkZ);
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
                        pendingStructureResult = new StructureScanResult(token, targetKey, result);
                    }
                }
            }
        }, "WCC-Preview-Structures");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        structureScanThread = thread;
        thread.start();
    }

    private void setShowStructures(boolean value) {
        if (showStructures == value) {
            return;
        }
        showStructures = value;
        layoutLeftPanel();
        if (!showStructures) {
            cancelStructureScan();
            currentStructureKey = regionKey(targetStructureRegionX(), targetStructureRegionZ());
            currentStructures = Collections.emptyList();
            currentStructuresReady = false;
            rebuildStructureMarkers();
            updateInfoText();
        } else {
            ensureSelectedRegionStructures();
            updateInfoText();
        }
    }

    private boolean isStructureTypeEnabled(String typeId) {
        Boolean value = structureFilters.get(typeId);
        return value == null || value.booleanValue();
    }

    private void setStructureTypeEnabled(String typeId, boolean enabled) {
        structureFilters.put(typeId, Boolean.valueOf(enabled));
        if (showStructures) {
            rebuildStructureMarkers();
            updateInfoText();
        }
    }

    private void rebuildStructureMarkers() {
        if (view != PreviewView.REGION || !showStructures || !currentStructuresReady || currentStructures.isEmpty()) {
            structureMarkers = Collections.emptyList();
            return;
        }
        List<UiChunkMap.Marker> markers = new ArrayList<UiChunkMap.Marker>(currentStructures.size());
        for (PreviewStructure structure : currentStructures) {
            if (!isStructureTypeEnabled(structure.getTypeId())) {
                continue;
            }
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
        closeData();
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
        updateRasterRequest();
    }

    private void updateBreadcrumb() {
        List<UiBreadcrumb.Segment> segments = new ArrayList<UiBreadcrumb.Segment>();
        if (view == PreviewView.WORLD) {
            segments.add(new UiBreadcrumb.Segment(translate("wcc.preview.world_map"), null));
            segments.add(new UiBreadcrumb.Segment(translate(mode.labelKey), null));
        } else {
            segments.add(new UiBreadcrumb.Segment(translate("wcc.preview.world_map"), () -> showWorldMap()));
            segments.add(new UiBreadcrumb.Segment(translate("wcc.preview.region_map", regionX, regionZ), null));
            segments.add(new UiBreadcrumb.Segment(translate(mode.labelKey), null));
        }
        breadcrumb.setSegments(segments);
    }

    private List<UiContextMenu.Item> contextMenuItems(final int cellX, final int cellZ, boolean region) {
        final int blockX;
        final int blockZ;
        if (region) {
            blockX = cellX * REGION_SIZE_CHUNKS * 16 + REGION_SIZE_CHUNKS * 8;
            blockZ = cellZ * REGION_SIZE_CHUNKS * 16 + REGION_SIZE_CHUNKS * 8;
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
        if (createWorldMode || view != PreviewView.WORLD || mc == null || mc.thePlayer == null) {
            return;
        }
        int playerChunkX = ((int) Math.floor(mc.thePlayer.posX)) >> 4;
        int playerChunkZ = ((int) Math.floor(mc.thePlayer.posZ)) >> 4;
        chunkMap.setViewCenter(playerChunkX + 0.5D, playerChunkZ + 0.5D);
        syncWorldCameraFromMap();
        selectedRegionX = Math.floorDiv(playerChunkX, REGION_SIZE_CHUNKS);
        selectedRegionZ = Math.floorDiv(playerChunkZ, REGION_SIZE_CHUNKS);
        chunkMap.setSelectedCell(selectedRegionX, selectedRegionZ, true);
        ensureSelectedRegionStructures();
        updateInfoText();
        updateRasterRequest();
    }

    private void updateInfoText() {
        if (infoList == null || width <= 0) {
            return;
        }
        List<String> lines = new ArrayList<String>();
        boolean cellPending = false;
        if (view == PreviewView.WORLD) {
            lines.add(
                EnumChatFormatting.AQUA + translate(
                    "wcc.preview.info.region",
                    Integer.valueOf(selectedRegionX),
                    Integer.valueOf(selectedRegionZ)));
            int minChunkX = selectedRegionX * REGION_SIZE_CHUNKS;
            int minChunkZ = selectedRegionZ * REGION_SIZE_CHUNKS;
            lines.add(
                EnumChatFormatting.GRAY + translate(
                    "wcc.preview.info.region_chunks",
                    Integer.valueOf(minChunkX),
                    Integer.valueOf(minChunkX + REGION_SIZE_CHUNKS - 1),
                    Integer.valueOf(minChunkZ),
                    Integer.valueOf(minChunkZ + REGION_SIZE_CHUNKS - 1)));
            PreviewCell cell = engine == null ? null : engine.getOrRequest(selectedRegionX, selectedRegionZ, true);
            if (cell == null) {
                cellPending = true;
            }
            appendCellDetails(lines, cell);
            appendRegionStructures(lines);
        } else {
            lines.add(
                EnumChatFormatting.AQUA + translate(
                    "wcc.preview.info.chunk",
                    Integer.valueOf(selectedChunkX),
                    Integer.valueOf(selectedChunkZ)));
            lines.add(
                EnumChatFormatting.GRAY + translate(
                    "wcc.preview.info.blocks",
                    Integer.valueOf(selectedChunkX * 16),
                    Integer.valueOf(selectedChunkX * 16 + 15),
                    Integer.valueOf(selectedChunkZ * 16),
                    Integer.valueOf(selectedChunkZ * 16 + 15)));
            PreviewCell cell = engine == null ? null : engine.getOrRequest(selectedChunkX, selectedChunkZ, false);
            if (cell == null) {
                cellPending = true;
            }
            appendCellDetails(lines, cell);
            appendChunkStructures(lines);
        }
        if (engine != null && engine.isRasterGenerating()) {
            lines.add(
                EnumChatFormatting.YELLOW
                    + translate("wcc.preview.info.generating", Integer.valueOf(engine.getRasterProgressPercent())));
        } else if (cellPending) {
            lines.add(EnumChatFormatting.GRAY + translate("wcc.preview.info.loading"));
        }
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + translate("wcc.preview.info.footer", Long.toString(activeSeed), activeProviderLabel));
        setInfoLines(lines);
    }

    private void appendCellDetails(List<String> lines, PreviewCell cell) {
        if (cell == null) {
            return;
        }
        if (cell.isError()) {
            lines.add(EnumChatFormatting.RED + translate("wcc.preview.info.error", cell.error));
            return;
        }
        lines.add(
            EnumChatFormatting.GRAY + translate("wcc.preview.info.kind", translate(kindLabelKey(cell.dominantKind))));
        lines.add(EnumChatFormatting.YELLOW + biomeSummary(cell));
        String band = translate("wcc.band." + ClimateBands.temperatureBand(cell.avgTemperature));
        if (cell.spansTemperature()) {
            lines.add(
                EnumChatFormatting.GOLD + translate(
                    "wcc.preview.info.temp_range",
                    fmt3(cell.avgTemperature),
                    fmt3(cell.minTemperature),
                    fmt3(cell.maxTemperature),
                    band));
        } else {
            lines.add(EnumChatFormatting.GOLD + translate("wcc.preview.info.temp", fmt3(cell.avgTemperature), band));
        }
        lines.add(EnumChatFormatting.DARK_AQUA + translate("wcc.preview.info.humidity", fmt3(cell.avgHumidity)));
        if (cell.spansHeight()) {
            lines.add(
                EnumChatFormatting.AQUA + translate(
                    "wcc.preview.info.height_range",
                    fmt1(cell.avgHeight),
                    fmt1(cell.minHeight),
                    fmt1(cell.maxHeight)));
        } else {
            lines.add(EnumChatFormatting.AQUA + translate("wcc.preview.info.height", fmt1(cell.avgHeight)));
        }
        if (cell.avgHeight < cell.seaLevel) {
            float avgDepth = cell.seaLevel - cell.avgHeight;
            float maxDepth = Math.max(avgDepth, cell.seaLevel - cell.minHeight);
            lines.add(
                EnumChatFormatting.DARK_AQUA + translate("wcc.preview.info.depth", fmt1(avgDepth), fmt1(maxDepth)));
        }
    }

    private void appendRegionStructures(List<String> lines) {
        if (!showStructures || structureSource == null) {
            return;
        }
        long targetKey = regionKey(targetStructureRegionX(), targetStructureRegionZ());
        if (!currentStructuresReady || currentStructureKey != targetKey) {
            return;
        }
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        for (String type : STRUCTURE_TYPES) {
            counts.put(type, Integer.valueOf(0));
        }
        int otherCount = 0;
        for (PreviewStructure structure : currentStructures) {
            if (!isStructureTypeEnabled(structure.getTypeId())) {
                continue;
            }
            Integer count = counts.get(structure.getTypeId());
            if (count != null) {
                counts.put(structure.getTypeId(), Integer.valueOf(count.intValue() + 1));
            } else {
                otherCount++;
            }
        }
        List<String> parts = new ArrayList<String>();
        for (String type : STRUCTURE_TYPES) {
            int count = counts.get(type)
                .intValue();
            if (count > 0) {
                parts.add(structureName(type) + (count > 1 ? " x" + count : ""));
            }
        }
        if (otherCount > 0) {
            parts.add(structureName("structure") + (otherCount > 1 ? " x" + otherCount : ""));
        }
        String joined = parts.isEmpty() ? translate("wcc.preview.info.structures_none") : joinParts(parts);
        lines.add(EnumChatFormatting.GOLD + translate("wcc.preview.info.structures", joined));
    }

    private void appendChunkStructures(List<String> lines) {
        if (!showStructures || structureSource == null || !currentStructuresReady) {
            return;
        }
        List<PreviewStructure> chunkStructures = new ArrayList<PreviewStructure>();
        for (PreviewStructure structure : currentStructures) {
            if (structure.getChunkX() == selectedChunkX && structure.getChunkZ() == selectedChunkZ
                && isStructureTypeEnabled(structure.getTypeId())) {
                chunkStructures.add(structure);
            }
        }
        int shown = Math.min(3, chunkStructures.size());
        for (int i = 0; i < shown; i++) {
            PreviewStructure structure = chunkStructures.get(i);
            lines.add(
                EnumChatFormatting.GOLD + translate(
                    "wcc.preview.info.structure",
                    structureName(structure.getTypeId()),
                    Integer.valueOf(structure.getBlockX()),
                    Integer.valueOf(structure.getBlockZ())));
        }
        if (chunkStructures.size() > shown) {
            lines.add(
                EnumChatFormatting.GOLD
                    + translate("wcc.preview.info.structure_more", Integer.valueOf(chunkStructures.size() - shown)));
        }
    }

    private static String structureName(String typeId) {
        String key = "wcc.preview.struct." + typeId;
        String translated = translate(key);
        if (translated == null || translated.equals(key)) {
            return translate("wcc.preview.struct.structure");
        }
        return translated;
    }

    private static String joinParts(List<String> values) {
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
            return translate("wcc.preview.info.biome", "Unknown");
        }
        List<String> parts = new ArrayList<String>();
        int limit = Math.min(3, cell.biomes.size());
        for (int i = 0; i < limit; i++) {
            PreviewCell.BiomeShare share = cell.biomes.get(i);
            String name = biomeName(share.biome);
            parts.add(name + " " + Math.round(share.fraction * 100.0F) + "%");
        }
        if (cell.biomes.size() > limit) {
            parts.add("+" + (cell.biomes.size() - limit));
        }
        String joined = joinParts(parts);
        if (cell.biomes.size() > 1) {
            return translate("wcc.preview.info.biomes", joined);
        }
        return translate("wcc.preview.info.biome", joined);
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

    private void setInfoLines(List<String> rawLines) {
        int wrapWidth = Math.max(30, infoList.width - 4);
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

    private void syncWorldView() {
        if (view != PreviewView.WORLD) {
            return;
        }
        syncWorldCameraFromMap();
        updateRasterRequest();
    }

    private void zoomAt(int steps, int mouseX, int mouseY) {
        if (view != PreviewView.WORLD) {
            return;
        }
        if (chunkMap.zoomBy(steps, mouseX, mouseY)) {
            syncWorldView();
        }
    }

    private void zoomCentered(int steps) {
        if (view != PreviewView.WORLD) {
            return;
        }
        if (chunkMap.zoomBy(steps)) {
            syncWorldView();
        }
    }

    private void pan(int directionX, int directionZ) {
        if (view != PreviewView.WORLD) {
            return;
        }
        double stepX = Math.max(1.0D, Math.round(chunkMap.getVisibleChunkWidth() / 8.0D));
        double stepZ = Math.max(1.0D, Math.round(chunkMap.getVisibleChunkHeight() / 8.0D));
        chunkMap.panChunks(directionX * stepX, directionZ * stepZ);
        syncWorldView();
    }

    @Override
    public void updateScreen() {
        seedField.tick();
        infoList.tick();
        chunkMap.tick();
        applyPendingStructureResult();
        if (engine != null) {
            boolean dirty = engine.consumeDirty();
            int progress = engine.isRasterGenerating() ? engine.getRasterProgressPercent() : -1;
            if (progress != lastRasterProgress) {
                lastRasterProgress = progress;
                dirty = true;
            }
            if (dirty) {
                updateInfoText();
            }
            updateRasterRequest();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        background.render(mouseX, mouseY);
        breadcrumb.render(mouseX, mouseY);
        leftPanel.render(mouseX, mouseY);
        chunkMap.render(mouseX, mouseY);
        boolean showGenerating = engine != null && visibleRasterLayer() == null && !chunkMap.isContextMenuOpen();
        generatingOverlay.visible = showGenerating;
        generatingText.visible = showGenerating;
        if (showGenerating) {
            int centerY = chunkMap.y + chunkMap.height / 2;
            generatingOverlay.x = chunkMap.x + 8;
            generatingOverlay.y = centerY - 10;
            generatingOverlay.width = Math.max(1, chunkMap.width - 16);
            generatingOverlay.height = 20;
            generatingText
                .setText(translate("wcc.preview.info.generating", Integer.valueOf(engine.getRasterProgressPercent())));
            generatingText.x = generatingOverlay.x;
            generatingText.y = centerY - 4;
            generatingText.width = generatingOverlay.width;
            generatingText.height = 10;
            generatingOverlay.render(mouseX, mouseY);
            generatingText.render(mouseX, mouseY);
        }
        zoomOutButton.render(mouseX, mouseY);
        zoomInButton.render(mouseX, mouseY);
        centerButton.render(mouseX, mouseY);
        backButton.render(mouseX, mouseY);
        closeButton.render(mouseX, mouseY);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (chunkMap.isContextMenuOpen()) {
            if (chunkMap.mouseClicked(mouseX, mouseY, mouseButton)) {
                return;
            }
        }
        if (createWorldMode && !seedField.contains(mouseX, mouseY)) {
            seedField.setFocused(false);
        }
        if (breadcrumb.mouseClicked(mouseX, mouseY, mouseButton)) {
            return;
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
            || backButton.mouseClicked(mouseX, mouseY, mouseButton)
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
        backButton.mouseReleased(mouseX, mouseY, button);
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
        if (view == PreviewView.WORLD && chunkMap.contains(mouseX, mouseY)) {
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
            if (view == PreviewView.REGION) {
                showWorldMap();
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
        if (view != PreviewView.WORLD) {
            return;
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
