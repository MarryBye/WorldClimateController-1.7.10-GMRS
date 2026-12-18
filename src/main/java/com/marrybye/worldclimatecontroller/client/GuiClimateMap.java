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
import com.marrybye.mbui.ui.UiIcons;
import com.marrybye.mbui.ui.UiPanel;
import com.marrybye.mbui.ui.UiText;
import com.marrybye.mbui.ui.UiTheme;
import com.marrybye.worldclimatecontroller.api.ClimateSample;
import com.marrybye.worldclimatecontroller.api.WorldClimate;

/**
 * Interactive WCC temperature map opened by {@code /wcc_climate}. The right side is a grid of chunk squares colored by
 * WCC temperature; hovering a square shows its temperature in the map tooltip and updates the left details panel.
 */
public class GuiClimateMap extends GuiScreen {

    private static final int COLUMNS = 32;
    private static final int ROWS = 24;

    private final long seed;
    private int centerChunkX;
    private int centerChunkZ;
    private int hoveredChunkX;
    private int hoveredChunkZ;
    private int selectedChunkX;
    private int selectedChunkZ;
    private int cellSize = 8;
    private int gap = 1;

    private WorldClimate climate;
    private int[][] cellColors = new int[COLUMNS][ROWS];

    private final UiBackground background = new UiBackground();
    private final UiBreadcrumb breadcrumb = new UiBreadcrumb();
    private final UiPanel leftPanel = new UiPanel();
    private final UiChunkMap chunkMap = new UiChunkMap();
    private final UiText infoText = new UiText("").setShadow(true)
        .setColor(UiTheme.TEXT);
    private final UiButton closeButton = new UiButton("").setIcon(UiIcons.CROSS);
    private final UiButton centerButton = new UiButton("").setIcon(UiIcons.PLACE);

    public GuiClimateMap(long seed, int centerChunkX, int centerChunkZ) {
        this.seed = seed;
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

        gap = 1;
        cellSize = Math.max(
            3,
            Math.min(
                12,
                Math.min((mapAreaWidth - (COLUMNS - 1) * gap) / COLUMNS, (mapAreaHeight - (ROWS - 1) * gap) / ROWS)));
        int mapWidth = COLUMNS * cellSize + (COLUMNS - 1) * gap;
        int mapHeight = ROWS * cellSize + (ROWS - 1) * gap;
        int mapX = mapAreaX + (mapAreaWidth - mapWidth) / 2;
        int mapY = mapAreaY + (mapAreaHeight - mapHeight) / 2;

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

        chunkMap.setGridSize(COLUMNS, ROWS)
            .setCellSize(cellSize)
            .setGap(gap)
            .setDrawTooltip(true);
        chunkMap.x = mapX;
        chunkMap.y = mapY;
        chunkMap.width = mapWidth;
        chunkMap.height = mapHeight;
        chunkMap.setColorProvider(new UiChunkMap.ColorProvider() {

            @Override
            public int colorAt(int chunkX, int chunkZ) {
                return colorForCell(chunkX, chunkZ);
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

        updateMapOrigin();
        refreshCellColors();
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
        int buttonGap = 4;
        closeButton.width = Math.max(60, closeButton.preferredWidth());
        centerButton.width = Math.max(60, centerButton.preferredWidth());
        closeButton.x = width - margin - closeButton.width;
        closeButton.y = height - 26;
        centerButton.x = closeButton.x - buttonGap - centerButton.width;
        centerButton.y = closeButton.y;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private void updateMapOrigin() {
        chunkMap.setOrigin(centerChunkX - COLUMNS / 2, centerChunkZ - ROWS / 2);
    }

    private void recenter() {
        updateMapOrigin();
        refreshCellColors();
        hoveredChunkX = centerChunkX;
        hoveredChunkZ = centerChunkZ;
        selectedChunkX = centerChunkX;
        selectedChunkZ = centerChunkZ;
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

    private void refreshCellColors() {
        int originX = chunkMap.getOriginChunkX();
        int originZ = chunkMap.getOriginChunkZ();
        for (int col = 0; col < COLUMNS; col++) {
            for (int row = 0; row < ROWS; row++) {
                int chunkX = originX + col;
                int chunkZ = originZ + row;
                float temp = climate.getTemperature(chunkX * 16 + 8, chunkZ * 16 + 8);
                cellColors[col][row] = colorForTemperature(temp);
            }
        }
    }

    private int colorForCell(int chunkX, int chunkZ) {
        int originX = chunkMap.getOriginChunkX();
        int originZ = chunkMap.getOriginChunkZ();
        int col = chunkX - originX;
        int row = chunkZ - originZ;
        if (col < 0 || col >= COLUMNS || row < 0 || row >= ROWS) {
            return 0xFF202020;
        }
        return cellColors[col][row];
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
            .append(StatCollector.translateToLocalFormatted("wcc.map.info.selected", selectedChunkX, selectedChunkZ))
            .append("\n\n")
            .append(StatCollector.translateToLocal("wcc.map.info.controls"));
        infoText.setText(text.toString());
        infoText.height = infoText.wrappedHeight();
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

    private void pan(int deltaChunksX, int deltaChunksZ) {
        centerChunkX += deltaChunksX;
        centerChunkZ += deltaChunksZ;
        recenter();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        background.render(mouseX, mouseY);
        breadcrumb.render(mouseX, mouseY);
        leftPanel.render(mouseX, mouseY);
        infoText.render(mouseX, mouseY);
        chunkMap.render(mouseX, mouseY);
        closeButton.render(mouseX, mouseY);
        centerButton.render(mouseX, mouseY);
    }

    @Override
    public void updateScreen() {
        chunkMap.tick();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (closeButton.mouseClicked(mouseX, mouseY, button) || centerButton.mouseClicked(mouseX, mouseY, button)) {
            return;
        }
        if (chunkMap.mouseClicked(mouseX, mouseY, button)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        closeButton.mouseReleased(mouseX, mouseY, button);
        centerButton.mouseReleased(mouseX, mouseY, button);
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
            int delta = Integer.signum(wheel) * 4;
            pan(0, -delta);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        switch (keyCode) {
            case Keyboard.KEY_ESCAPE:
                mc.displayGuiScreen(null);
                return;
            case Keyboard.KEY_LEFT:
            case Keyboard.KEY_A:
                pan(-4, 0);
                return;
            case Keyboard.KEY_RIGHT:
            case Keyboard.KEY_D:
                pan(4, 0);
                return;
            case Keyboard.KEY_UP:
            case Keyboard.KEY_W:
                pan(0, -4);
                return;
            case Keyboard.KEY_DOWN:
            case Keyboard.KEY_S:
                pan(0, 4);
                return;
            default:
                break;
        }
    }

    private static String translate(String key) {
        return StatCollector.translateToLocal(key);
    }
}
