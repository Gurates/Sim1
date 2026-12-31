package rsim2.ui;

import imgui.ImGui;
import imgui.ImGuiStyle;
import imgui.gl3.ImGuiImplGl3;
import imgui.glfw.ImGuiImplGlfw;

public class ImGuiLayer {
    private final ImGuiImplGlfw imguiGlfw = new ImGuiImplGlfw();
    private final ImGuiImplGl3 imguiGl3 = new ImGuiImplGl3();

    public void init(long windowHandle) {
        ImGui.createContext();

        applyCustomStyle();

        imguiGlfw.init(windowHandle, true);
        imguiGl3.init("#version 330");
    }

    private void applyCustomStyle() {
        Theme.applyColors();

        ImGuiStyle style = ImGui.getStyle();

        style.setWindowPadding(12.0f, 12.0f);
        style.setFramePadding(8.0f, 6.0f);
        style.setItemSpacing(8.0f, 8.0f);
        style.setItemInnerSpacing(6.0f, 6.0f);

        style.setWindowRounding(4.0f);
        style.setFrameRounding(4.0f);
        style.setGrabRounding(4.0f);
        style.setPopupRounding(4.0f);
        style.setScrollbarRounding(4.0f);

        style.setWindowBorderSize(1.0f);
        style.setFrameBorderSize(1.0f);
        style.setPopupBorderSize(1.0f);
    }

    public void newFrame() {
        imguiGlfw.newFrame();
        imguiGl3.newFrame();
        ImGui.newFrame();
    }

    public void render() {
        ImGui.render();
        imguiGl3.renderDrawData(ImGui.getDrawData());
    }

    public void dispose() {
        ImGui.destroyContext();
    }
}
