package rsim2.ui;

import imgui.ImGui;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import rsim2.telemetry.SystemMonitor;

import java.util.Locale;

public final class StatusBar {
    static final float HEIGHT = 24.0f;

    private static final float START_X = 12.0f;
    private static final float ITEM_WIDTH = 84.0f;
    private static final float LABEL_GAP = 6.0f;
    private static final double FPS_INTERVAL = 0.5;
    private static final double GIGABYTE = 1024.0 * 1024.0 * 1024.0;

    private final SystemMonitor monitor = new SystemMonitor();
    private final int fpsLimit;
    private double intervalStart = -1;
    private int frames;
    private double fps = -1;

    public StatusBar(int fpsLimit) {
        this.fpsLimit = fpsLimit;
        monitor.start();
    }

    public void render() {
        countFrame(ImGui.getTime());
        SystemMonitor.Usage usage = monitor.usage();

        float displayHeight = ImGui.getIO().getDisplaySizeY();
        ImGui.setNextWindowPos(0.0f, displayHeight - HEIGHT, ImGuiCond.Always);
        ImGui.setNextWindowSize(ImGui.getIO().getDisplaySizeX(), HEIGHT, ImGuiCond.Always);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowMinSize, 1.0f, 1.0f);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, 0.0f);
        ImGui.begin("Status Bar", ImGuiWindowFlags.NoDecoration | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoFocusOnAppearing
                | ImGuiWindowFlags.NoBringToFrontOnFocus | ImGuiWindowFlags.NoNav);
        ImGui.popStyleVar(2);

        item(0, "FPS", fps < 0 ? "--" : String.format(Locale.ROOT, "%.0f", fps),
                (fps <= 0 ? "" : String.format(Locale.ROOT, "%.1f ms per frame\n", 1000.0 / fps))
                        + (fpsLimit > 0 ? "Limited to " + fpsLimit + " FPS" : "No FPS limit"));
        item(1, "CPU", percent(usage.cpu()),
                "Whole computer: " + percent(usage.cpu()) + "\nRSim2: " + percent(usage.appCpu()));
        item(2, "GPU", percent(usage.gpu()), usage.gpu() < 0 ? "GPU usage is available only on Windows"
                : "Whole computer: " + percent(usage.gpu()) + "\nRSim2: " + percent(usage.appGpu()));
        item(3, "RAM", usage.memoryTotal() == 0 ? "--" : String.format(Locale.ROOT, "%.1f / %.1f GB",
                        usage.memoryUsed() / GIGABYTE, usage.memoryTotal() / GIGABYTE),
                String.format(Locale.ROOT, "RSim2: %.1f GB reserved", usage.appMemory() / GIGABYTE));

        ImGui.end();
    }

    private void countFrame(double now) {
        if (intervalStart < 0) {
            intervalStart = now;
            return;
        }
        frames++;
        double elapsed = now - intervalStart;
        if (elapsed < FPS_INTERVAL) return;
        fps = frames / elapsed;
        frames = 0;
        intervalStart = now;
    }

    private static void item(int slot, String label, String value, String tooltip) {
        ImGui.setCursorPos(START_X + slot * ITEM_WIDTH, (HEIGHT - ImGui.getTextLineHeight()) * 0.5f);
        ImGui.beginGroup();
        ImGui.textDisabled(label);
        ImGui.sameLine(0.0f, LABEL_GAP);
        // text() and setTooltip() would read % as a format code.
        ImGui.textUnformatted(value);
        ImGui.endGroup();
        if (ImGui.isItemHovered()) {
            ImGui.beginTooltip();
            ImGui.textUnformatted(tooltip);
            ImGui.endTooltip();
        }
    }

    private static String percent(double value) {
        return value < 0 ? "--" : String.format(Locale.ROOT, "%.0f%%", value);
    }
}
