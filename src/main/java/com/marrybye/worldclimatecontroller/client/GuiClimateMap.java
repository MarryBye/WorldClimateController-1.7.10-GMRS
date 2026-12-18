package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.marrybye.mbui.ui.UiBackground;
import com.marrybye.mbui.ui.UiBreadcrumb;
import com.marrybye.mbui.ui.UiButton;
import com.marrybye.mbui.ui.UiChunkMap;
import com.marrybye.mbui.ui.UiContextMenu;
import com.marrybye.mbui.ui.UiIcons;
import com.marrybye.mbui.ui.UiPanel;
import com.marrybye.mbui.ui.UiText;
import com.marrybye.mbui.ui.UiTheme;
import com.marrybye.worldclimatecontroller.api.ClimateSample;
import com.marrybye.worldclimatecontroller.api.WorldClimate;
import com.marrybye.worldclimatecontroller.network.PacketClimateTeleport;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

/**
 * Interactive WCC temperature map opened by {@code /wcc_climate}. The right side is a texture-backed chunk map colored
 * by WCC temperature; hovering a chunk shows its temperature in the map tooltip and updates the left details panel.
 * The mouse wheel and zoom buttons change the scale from individual chunks out to full temperature zones.
 */
public class GuiClimateMap extends GuiScreen {

    private static final float MIN_ZOOM = 0.125F;
    private static final float MAX_ZOOM = 16.0F;
    private static final float DEFAULT_ZOOM = 1.0F;
    private static final int MAX_MAP_TEXELS = 8192;

    private final long seed;
    private final boolean canTeleport;
    private int centerChunkX;
    private int centerChunkZ;
    private int hoveredChunkX;
    private int hoveredChunkZ;
    private int selectedChunkX;
    private int selectedChunkZ;

    private WorldClimate climate;
    private boolean mapConfigured;

    private final UiBackground background = new UiBackground();
    private final UiBreadcrumb breadcrumb = new UiBreadcrumb();
    private final UiPanel leftPanel = new UiPanel();
    private final UiChunkMap chunkMap = new UiChunkMap();
    private final UiText infoText = new UiText("").setShadow(true)
        .setColor(UiTheme.TEXT);
    private final UiButton closeButton = new UiButton("").setIcon(UiIcons.CROSS);
    private final UiButton centerButton = new UiButton("").setIcon(UiIcons.PLACE);
    private final UiButton zoomOutButton = new UiButton("").setIcon(UiIcons.REMOVE);
    private final UiButton zoomInButton = new UiButton("").setIcon(UiIcons.ADD);

    public GuiClimateMap(long seed, int centerChunkX, int centerChunkZ, boolean canTeleport) {
        this.seed = seed;
        this.canTeleport = canTeleport;
        this.centerChunkX = centerChunkX;
        this.centerChunkZ = centerChunkZ;
        this.hoveredChunkX = centerChunkX;
        this.hoveredChunkZ = centerChunkZ;
        this.selectedChunkX = centerChunkX;
        this.selectedChunkZ = centerChunkZ;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        climate = WorldClimate.forSeed(seed);

        int margin = 10;
        int top = 28;
        int bottom = 34;
        int leftWidth = Math.min(220, Math.max(150, width / 4));
        int mapAreaX = margin + leftWidth + 8;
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
        leftPanel.setClip(false);

        infoText.x = leftPanel.contentX() + 2;
        infoText.y = leftPanel.contentY() + 2;
        infoText.width = leftPanel.contentWidth() - 4;
        infoText.setWrapWidth(infoText.width);

        if (!mapConfigured) {
            chunkMap.setCenterChunk(centerChunkX, centerChunkZ)
                .setZoomLimits(MIN_ZOOM, MAX_ZOOM)
                .setZoom(DEFAULT_ZOOM)
                .setMaxTexels(MAX_MAP_TEXELS)
                .setDrawGrid(true)
                .setDrawTooltip(true);
            mapConfigured = true;
        }
        chunkMap.x = mapAreaX;
        chunkMap.y = mapAreaY;
        chunkMap.width = mapAreaWidth;
        chunkMap.height = mapAreaHeight;
        chunkMap.setColorProvider(new UiChunkMap.ColorProvider() {

            @Override
            public int colorAt(int chunkX, int chunkZ) {
                float temp = climate.getTemperature(chunkX * 16 + 8, chunkZ * 16 + 8);
                return colorForTemperature(temp);
            }
        });
        chunkMap.setTooltipProvider(new UiChunkMap.TooltipProvider() {

            @Override
            public List<String> linesAt(int chunkX, int chunkZ) {
                return tooltipForCell(chunkX, chunkZ);
            }
        });
        chunkMap.setHoverListener(new UiChunkMap.CellListener() {

            @Override
            public void onCell(int chunkX, int chunkZ, int button) {
                hoveredChunkX = chunkX;
                hoveredChunkZ = chunkZ;
                updateInfoText();
            }
        });
        chunkMap.setClickListener(new UiChunkMap.CellListener() {

            @Override
            public void onCell(int chunkX, int chunkZ, int button) {
                selectedChunkX = chunkX;
                selectedChunkZ = chunkZ;
                hoveredChunkX = chunkX;
                hoveredChunkZ = chunkZ;
                updateInfoText();
            }
        });
        chunkMap.setContextMenuProvider(new UiChunkMap.ContextMenuProvider() {

            @Override
            public List<UiContextMenu.Item> itemsAt(final int chunkX, final int chunkZ) {
                final int blockX = chunkX * 16 + 8;
                final int blockZ = chunkZ * 16 + 8;
                List<UiContextMenu.Item> items = new ArrayList<UiContextMenu.Item>();
                items
                    .add(new UiContextMenu.Item(translate("wcc.map.context.copy_coords"), UiIcons.COPY, new Runnable() {

                        @Override
                        public void run() {
                            GuiScreen.setClipboardString(blockX + " " + blockZ);
                        }
                    }));
                items.add(
                    new UiContextMenu.Item(translate("wcc.map.context.teleport"), UiIcons.TELEPORT, new Runnable() {

                        @Override
                        public void run() {
                            teleportTo(blockX, blockZ);
                        }
                    }).setEnabled(canTeleport));
                return items;
            }
        });

        centerChunkX = chunkMap.getCenterChunkX();
        centerChunkZ = chunkMap.getCenterChunkZ();
        updateInfoText();

        breadcrumb.x = margin;
        breadcrumb.y = 8;
        breadcrumb.width = width - margin * 2;
        breadcrumb.height = 12;
        updateBreadcrumb();

        closeButton.height = UiTheme.BUTTON_HEIGHT;
        closeButton.setLabel(translate("wcc.map.close"));
        closeButton.setOnPress(new Runnable() {

            @Override
            public void run() {
                mc.displayGuiScreen(null);
            }
        });
        centerButton.height = UiTheme.BUTTON_HEIGHT;
        centerButton.setLabel(translate("wcc.map.center"));
        centerButton.setOnPress(new Runnable() {

            @Override
            public void run() {
                if (mc.thePlayer != null) {
                    centerChunkX = (int) Math.floor(mc.thePlayer.posX) >> 4;
                    centerChunkZ = (int) Math.floor(mc.thePlayer.posZ) >> 4;
                    recenter();
                }
            }
        });
        zoomOutButton.height = UiTheme.BUTTON_HEIGHT;
        zoomOutButton.setLabel(translate("wcc.map.zoom_out"));
        zoomOutButton.setOnPress(new Runnable() {

            @Override
            public void run() {
                zoomCentered(-1);
            }
        });
        zoomInButton.height = UiTheme.BUTTON_HEIGHT;
        zoomInButton.setLabel(translate("wcc.map.zoom_in"));
        zoomInButton.setOnPress(new Runnable() {

            @Override
            public void run() {
                zoomCentered(1);
            }
        });
        int buttonGap = 4;
        closeButton.width = Math.max(60, closeButton.preferredWidth());
        centerButton.width = Math.max(60, centerButton.preferredWidth());
        closeButton.x = width - margin - closeButton.width;
        closeButton.y = height - 26;
        centerButton.x = closeButton.x - buttonGap - centerButton.width;
        centerButton.y = closeButton.y;
        zoomOutButton.width = Math.max(20, zoomOutButton.preferredWidth());
        zoomInButton.width = Math.max(20, zoomInButton.preferredWidth());
        zoomOutButton.x = margin;
        zoomOutButton.y = height - 26;
        zoomInButton.x = zoomOutButton.x + zoomOutButton.width + buttonGap;
        zoomInButton.y = zoomOutButton.y;
    }

    @Override
    public void onGuiClosed() {
        chunkMap.dispose();
        Keyboard.enableRepeatEvents(false);
    }

    private void teleportTo(int blockX, int blockZ) {
        if (!canTeleport) {
            return;
        }
        WccNetwork.CHANNEL.sendToServer(new PacketClimateTeleport(blockX, blockZ));
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    private void recenter() {
        chunkMap.setCenterChunk(centerChunkX, centerChunkZ);
        hoveredChunkX = centerChunkX;
        hoveredChunkZ = centerChunkZ;
        selectedChunkX = centerChunkX;
        selectedChunkZ = centerChunkZ;
        updateBreadcrumb();
        updateInfoText();
    }

    private void syncView() {
        centerChunkX = chunkMap.getCenterChunkX();
        centerChunkZ = chunkMap.getCenterChunkZ();
        updateBreadcrumb();
        updateInfoText();
    }

    private void updateBreadcrumb() {
        List<UiBreadcrumb.Segment> segments = new ArrayList<UiBreadcrumb.Segment>();
        segments.add(new UiBreadcrumb.Segment(translate("wcc.map.title"), null));
        segments.add(
            new UiBreadcrumb.Segment(
                StatCollector.translateToLocalFormatted("wcc.map.center_chunk", centerChunkX, centerChunkZ),
                null));
        breadcrumb.setSegments(segments);
    }

    private List<String> tooltipForCell(int chunkX, int chunkZ) {
        ClimateSample sample = climate.sample(chunkX * 16 + 8, chunkZ * 16 + 8);
        List<String> lines = new ArrayList<String>();
        lines.add(
            EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted("wcc.map.tooltip.chunk", chunkX, chunkZ));
        lines.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocalFormatted("wcc.map.tooltip.block", chunkX * 16 + 8, chunkZ * 16 + 8));
        lines.add(
            EnumChatFormatting.YELLOW + StatCollector.translateToLocalFormatted(
                "wcc.map.tooltip.temperature",
                String.format(Locale.ROOT, "%.3f", sample.getTemperature())));
        lines.add(
            EnumChatFormatting.GREEN + StatCollector.translateToLocalFormatted(
                "wcc.map.tooltip.band",
                StatCollector.translateToLocal("wcc.band." + sample.getTemperatureBand())));
        lines.add(
            EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted(
                "wcc.map.tooltip.humidity",
                String.format(Locale.ROOT, "%.3f", sample.getHumidity())));
        return lines;
    }

    private void updateInfoText() {
        int cx = hoveredChunkX;
        int cz = hoveredChunkZ;
        ClimateSample sample = climate.sample(cx * 16 + 8, cz * 16 + 8);
        int visibleWidth = Math.max(1, (int) Math.round(chunkMap.getVisibleChunkWidth()));
        int visibleHeight = Math.max(1, (int) Math.round(chunkMap.getVisibleChunkHeight()));
        StringBuilder text = new StringBuilder();
        text.append(StatCollector.translateToLocalFormatted("wcc.map.info.chunk", cx, cz))
            .append('\n')
            .append(StatCollector.translateToLocalFormatted("wcc.map.info.block", cx * 16 + 8, cz * 16 + 8))
            .append('\n')
            .append(
                StatCollector.translateToLocalFormatted(
                    "wcc.map.info.temperature",
                    String.format(Locale.ROOT, "%.3f", sample.getTemperature())))
            .append('\n')
            .append(
                StatCollector.translateToLocalFormatted(
                    "wcc.map.info.band",
                    StatCollector.translateToLocal("wcc.band." + sample.getTemperatureBand())))
            .append('\n')
            .append(
                StatCollector.translateToLocalFormatted(
                    "wcc.map.info.humidity",
                    String.format(Locale.ROOT, "%.3f", sample.getHumidity())))
            .append('\n')
            .append(StatCollector.translateToLocalFormatted("wcc.map.info.view", visibleWidth, visibleHeight))
            .append('\n')
            .append(StatCollector.translateToLocalFormatted("wcc.map.info.zoom", formatZoom(chunkMap.getZoom())))
            .append('\n')
            .append(StatCollector.translateToLocalFormatted("wcc.map.info.selected", selectedChunkX, selectedChunkZ))
            .append("\n\n")
            .append(StatCollector.translateToLocal("wcc.map.info.controls"));
        infoText.setText(text.toString());
        infoText.height = infoText.wrappedHeight();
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

    private static int colorForTemperature(float temperature) {
        double[] stops = { -0.80D, -0.45D, -0.15D, 0.20D, 0.55D, 0.90D };
        int[] colors = { 0x3547A8, 0x3F76E4, 0x4FA3D9, 0x67C26B, 0xE6C34A, 0xD9534F };
        double t = Math.max(stops[0], Math.min(stops[stops.length - 1], temperature));
        int index = 0;
        while (index < stops.length - 2 && t > stops[index + 1]) {
            index++;
        }
        double local = (t - stops[index]) / (stops[index + 1] - stops[index]);
        int from = colors[index];
        int to = colors[index + 1];
        int r = (int) Math.round(((from >> 16) & 255) * (1.0D - local) + ((to >> 16) & 255) * local);
        int g = (int) Math.round(((from >> 8) & 255) * (1.0D - local) + ((to >> 8) & 255) * local);
        int b = (int) Math.round((from & 255) * (1.0D - local) + (to & 255) * local);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void pan(int directionX, int directionZ) {
        double stepX = Math.max(1.0D, Math.round(chunkMap.getVisibleChunkWidth() / 8.0D));
        double stepZ = Math.max(1.0D, Math.round(chunkMap.getVisibleChunkHeight() / 8.0D));
        chunkMap.panChunks(directionX * stepX, directionZ * stepZ);
        syncView();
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

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        background.render(mouseX, mouseY);
        breadcrumb.render(mouseX, mouseY);
        leftPanel.render(mouseX, mouseY);
        infoText.render(mouseX, mouseY);
        closeButton.render(mouseX, mouseY);
        centerButton.render(mouseX, mouseY);
        zoomOutButton.render(mouseX, mouseY);
        zoomInButton.render(mouseX, mouseY);
        chunkMap.render(mouseX, mouseY);
    }

    @Override
    public void updateScreen() {
        chunkMap.tick();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (chunkMap.mouseClicked(mouseX, mouseY, button)) {
            return;
        }
        if (closeButton.mouseClicked(mouseX, mouseY, button) || centerButton.mouseClicked(mouseX, mouseY, button)
            || zoomOutButton.mouseClicked(mouseX, mouseY, button)
            || zoomInButton.mouseClicked(mouseX, mouseY, button)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        closeButton.mouseReleased(mouseX, mouseY, button);
        centerButton.mouseReleased(mouseX, mouseY, button);
        zoomOutButton.mouseReleased(mouseX, mouseY, button);
        zoomInButton.mouseReleased(mouseX, mouseY, button);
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
        if (chunkMap.contains(mouseX, mouseY)) {
            zoomAt(Integer.signum(wheel), mouseX, mouseY);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE && chunkMap.closeContextMenu()) {
            return;
        }
        switch (keyCode) {
            case Keyboard.KEY_ESCAPE:
                mc.displayGuiScreen(null);
                return;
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
}
