package rsim2.ui;

import imgui.ImGui;
import imgui.flag.ImGuiCol;

final class Theme {
    static final int MUTED = color(0x8B9098);
    static final int LINK = color(0x7FB0DE);
    static final int SUCCESS = color(0x7DB88A);
    static final int WARNING = color(0xD9AC63);
    static final int DANGER_TEXT = color(0xE07F78);

    static final int ACCENT = color(0x3A73AB);
    static final int ACCENT_HOVER = color(0x4785C0);
    static final int ACCENT_SOFT = color(0x3A73AB, 0.45f);
    static final int ACCENT_SOFT_HOVER = color(0x3A73AB, 0.65f);
    static final int DANGER = color(0xB8443F);
    static final int DANGER_HOVER = color(0xCB5650);
    static final int DANGER_SOFT = color(0xB8443F, 0.18f);
    static final int DANGER_SOFT_HOVER = color(0xB8443F, 0.35f);
    static final int SUCCESS_SOFT = color(0x7DB88A, 0.25f);

    static final int SECTION = color(0x2F3237);

    private Theme() {}

    static void applyColors() {
        ImGui.styleColorsDark();

        int panel = color(0x26282C);
        int field = color(0x33363B);
        int hover = color(0x3E4248);
        int line = color(0x17181A);
        int grab = color(0x5B8DBF);
        int clear = color(0x000000, 0.0f);

        set(panel, ImGuiCol.WindowBg, ImGuiCol.TitleBg, ImGuiCol.TitleBgActive, ImGuiCol.TitleBgCollapsed,
                ImGuiCol.MenuBarBg);
        set(clear, ImGuiCol.ChildBg, ImGuiCol.BorderShadow, ImGuiCol.ScrollbarBg);
        set(color(0x2D3035), ImGuiCol.PopupBg);
        set(line, ImGuiCol.Border, ImGuiCol.Separator);
        set(field, ImGuiCol.FrameBg, ImGuiCol.Button, ImGuiCol.TableHeaderBg);
        set(hover, ImGuiCol.FrameBgHovered, ImGuiCol.FrameBgActive, ImGuiCol.ButtonHovered, ImGuiCol.ScrollbarGrab,
                ImGuiCol.TableBorderLight, ImGuiCol.TableBorderStrong);
        set(color(0x4A4F57), ImGuiCol.ButtonActive, ImGuiCol.ScrollbarGrabHovered, ImGuiCol.ScrollbarGrabActive);
        set(color(0x3A73AB, 0.35f), ImGuiCol.Header, ImGuiCol.TextSelectedBg);
        set(color(0x3A73AB, 0.25f), ImGuiCol.HeaderHovered, ImGuiCol.ResizeGrip);
        set(ACCENT_SOFT, ImGuiCol.HeaderActive);
        set(grab, ImGuiCol.CheckMark, ImGuiCol.SliderGrab, ImGuiCol.SeparatorHovered, ImGuiCol.ResizeGripHovered,
                ImGuiCol.DragDropTarget, ImGuiCol.NavHighlight);
        set(color(0x74A3D1), ImGuiCol.SliderGrabActive, ImGuiCol.SeparatorActive, ImGuiCol.ResizeGripActive);
        set(color(0xD6D8DC), ImGuiCol.Text);
        set(MUTED, ImGuiCol.TextDisabled);
    }

    static void pushButton(int color, int hover) {
        ImGui.pushStyleColor(ImGuiCol.Button, color);
        ImGui.pushStyleColor(ImGuiCol.ButtonHovered, hover);
        ImGui.pushStyleColor(ImGuiCol.ButtonActive, color);
    }

    static void popButton() {
        ImGui.popStyleColor(3);
    }

    static boolean section(String label) {
        return section(label, 0);
    }

    static boolean section(String label, int flags) {
        ImGui.pushStyleColor(ImGuiCol.Header, SECTION);
        boolean open = ImGui.collapsingHeader(label, flags);
        ImGui.popStyleColor();
        return open;
    }

    private static void set(int color, int... ids) {
        for (int id : ids) ImGui.getStyle().setColor(id, color);
    }

    private static int color(int rgb) {
        return color(rgb, 1.0f);
    }

    // ImGui packs colors as ABGR.
    private static int color(int rgb, float alpha) {
        return Math.round(alpha * 255) << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF;
    }
}
