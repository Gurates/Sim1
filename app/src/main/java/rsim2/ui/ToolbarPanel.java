package rsim2.ui;

import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiHoveredFlags;
import imgui.flag.ImGuiSliderFlags;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImBoolean;
import imgui.type.ImFloat;
import imgui.type.ImInt;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import java.nio.file.Path;
import java.util.Locale;
import rsim2.core.Engine;
import rsim2.editor.EnvironmentModelImporter;
import rsim2.editor.ModelImporter;
import rsim2.editor.SelectionManager;
import rsim2.editor.UpAxis;
import rsim2.editor.commands.CommandHistory;
import rsim2.editor.commands.ImportModelCommand;
import rsim2.io.MotionSequenceIO;
import rsim2.motion.MotionPlayer;
import rsim2.motion.MotionSequence;
import rsim2.scene.SceneNode;

import static org.lwjgl.system.MemoryStack.stackPush;

public class ToolbarPanel {
    private static final float BAR_HEIGHT = 40.0f;
    private static final float ITEM_HEIGHT = 24.0f;
    private static final float PANEL_BUTTONS_WIDTH = 387.0f;
    private static final long SAVED_NOTICE_MS = 2000;

    private final Engine engine;
    private SceneNode rootNode;
    private final SelectionManager selectionManager;
    private CommandHistory commandHistory;

    private final ImInt selectedUpAxisIdx = new ImInt(0);
    private int importTypePending = 0;
    private final AIPanel aiPanel;
    private BridgePanel bridgePanel;
    private CollisionPanel collisionPanel;
    private final McpPanel mcpPanel;
    private String motionError = "";
    private boolean motionErrorPending;
    private long savedAt;
    private final SceneObjectHierarchy sceneObjectHierarchy = new SceneObjectHierarchy();

    public ToolbarPanel(Engine engine, SceneNode rootNode, SelectionManager selectionManager,
            CommandHistory commandHistory, AIPanel aiPanel) {
        this(engine, rootNode, selectionManager, commandHistory, aiPanel, null, null);
    }

    public ToolbarPanel(Engine engine, SceneNode rootNode, SelectionManager selectionManager,
            CommandHistory commandHistory, AIPanel aiPanel, BridgePanel bridgePanel) {
        this(engine, rootNode, selectionManager, commandHistory, aiPanel, bridgePanel, null);
    }

    public ToolbarPanel(Engine engine, SceneNode rootNode, SelectionManager selectionManager,
            CommandHistory commandHistory, AIPanel aiPanel, BridgePanel bridgePanel, CollisionPanel collisionPanel) {
        this.engine = engine;
        this.mcpPanel = new McpPanel(engine.getMcpBridge());
        this.rootNode = rootNode;
        this.selectionManager = selectionManager;
        this.commandHistory = commandHistory;
        this.aiPanel = aiPanel;
        this.bridgePanel = bridgePanel;
        this.collisionPanel = collisionPanel;
    }

    public void setCollisionPanel(CollisionPanel collisionPanel) {
        this.collisionPanel = collisionPanel;
    }

    public void setBridgePanel(BridgePanel bridgePanel) {
        this.bridgePanel = bridgePanel;
    }

    public void setRootNode(SceneNode rootNode) {
        this.rootNode = rootNode;
        motionError = "";
    }

    public void setCommandHistory(CommandHistory commandHistory) {
        this.commandHistory = commandHistory;
    }

    public void render() {
        float displayWidth = ImGui.getIO().getDisplaySizeX();

        ImGui.setNextWindowPos(0.0f, 0.0f, ImGuiCond.Always);
        ImGui.setNextWindowSize(displayWidth, BAR_HEIGHT, ImGuiCond.Always);

        int flags = ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoResize
                | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoTitleBar
                | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.MenuBar;

        // Menu bar height follows the frame padding.
        ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 8.0f, (BAR_HEIGHT - ImGui.getFontSize()) * 0.5f);
        ImGui.begin("Toolbar", flags);
        boolean barVisible = ImGui.beginMenuBar();
        if (barVisible) renderMenus();
        ImGui.popStyleVar();

        if (barVisible) {
            float panelButtonsX = displayWidth - PANEL_BUTTONS_WIDTH - 12.0f;
            renderSavedNotice();
            renderPlayback();
            renderTimeline(panelButtonsX);
            renderPanelButtons(panelButtonsX);
            ImGui.endMenuBar();
        }
        renderMotionError();
        ImGui.end();

        mcpPanel.render();
        sceneObjectHierarchy.render(rootNode, selectionManager);
    }

    private static void nextItem() {
        ImGui.sameLine();
        ImGui.setCursorPosY((BAR_HEIGHT - ITEM_HEIGHT) * 0.5f);
    }

    private void renderMenus() {
        if (ImGui.beginMenu("File")) {
            if (ImGui.menuItem("Load Project...", "Ctrl+O")) openProject();
            if (ImGui.menuItem("Save Project", "Ctrl+S")) saveProject();
            if (ImGui.menuItem("Save Project As...", "Ctrl+Shift+S")) saveProjectAs();
            ImGui.separator();
            if (ImGui.menuItem("Import Robot...")) importRobot();
            if (ImGui.menuItem("Import Object...")) EnvironmentModelImporter.importModel();
            ImGui.endMenu();
        }
        if (ImGui.beginMenu("Scene")) {
            renderSceneMenu();
            ImGui.endMenu();
        }
        if (ImGui.beginMenu("Motion")) {
            renderMotionMenu(engine.getMotionPlayer());
            ImGui.endMenu();
        }
    }

    private void renderSceneMenu() {
        String saveBlockReason = engine.sceneSaveBlockReason();
        if (ImGui.menuItem("Save Scene", "", false, saveBlockReason == null) && engine.saveScene()) {
            savedAt = System.currentTimeMillis();
        }
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip(saveBlockReason != null ? saveBlockReason
                    : "Remember the current scene for Reset Scene.\nKept until you close RSim2 or load another robot.");
        }

        String resetBlockReason = engine.sceneResetBlockReason();
        if (ImGui.menuItem("Reset Scene", "", false, resetBlockReason == null)) engine.resetScene();
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip(resetBlockReason != null ? resetBlockReason
                    : "Return to the saved scene.\nClears the current motion and undo history.");
        }
    }

    private void renderMotionMenu(MotionPlayer player) {
        MotionSequence sequence = player.getSequence();
        if (sequence != null) {
            ImGui.textDisabled(String.format("%s (%.2fs)", sequence.getName(), sequence.getDurationSeconds()));
            ImGui.separator();
        }

        boolean canLoad = !player.isPlaying() && !engine.hasActiveMotionTask() && !player.isReplayingEvents();
        if (ImGui.menuItem("Load Motion...", "", false, canLoad)) chooseMotionFile(player, false);

        boolean incomplete = sequence != null && sequence.isIncomplete();
        boolean canSave = sequence != null && sequence.hasKeyframes() && !incomplete && !engine.hasActiveMotionTask();
        if (ImGui.menuItem("Save Motion...", "", false, canSave)) chooseMotionFile(player, true);
        if (incomplete && ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip("Only completed interactions can be saved.");
        }

        ImGui.separator();
        String resetBlockReason = engine.robotPoseResetBlockReason();
        if (ImGui.menuItem("Reset Pose", "", false, resetBlockReason == null)) engine.resetRobotPose();
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip(resetBlockReason != null ? resetBlockReason : "Return the robot to its scene-load pose");
        }
    }

    private void renderSavedNotice() {
        ImGui.sameLine();
        float x = ImGui.getCursorPosX() + 6.0f;
        ImGui.setCursorPosX(x);
        if (System.currentTimeMillis() - Math.max(savedAt, engine.getLastAutoSaveTime()) < SAVED_NOTICE_MS) {
            ImGui.textColored(Theme.SUCCESS, "Saved");
        }
        // Reserved so the playback buttons do not shift.
        ImGui.setCursorPosX(x + ImGui.calcTextSize("Saved").x + 8.0f);
        ImGui.setCursorPosY((BAR_HEIGHT - ITEM_HEIGHT) * 0.5f);
    }

    private void renderPlayback() {
        MotionPlayer motionPlayer = engine.getMotionPlayer();
        boolean hasSequence = (motionPlayer != null && motionPlayer.hasSequence());
        boolean isPlaying = (motionPlayer != null && motionPlayer.isPlaying()) || engine.isMovingToMotionStart();
        String playbackBlockReason = isPlaying ? null : engine.motionPlaybackBlockReason();
        if (isPlaying) {
            Theme.pushButton(Theme.ACCENT, Theme.ACCENT_HOVER);
            if (ImGui.button("|| Pause", 72.0f, ITEM_HEIGHT)) {
                engine.pauseMotion();
            }
            Theme.popButton();
        } else {
            if (hasSequence) {
                Theme.pushButton(Theme.ACCENT, Theme.ACCENT_HOVER);
            }
            ImGui.beginDisabled(playbackBlockReason != null);
            if (ImGui.button("> Play", 72.0f, ITEM_HEIGHT)) {
                try {
                    engine.playMotion();
                } catch (IllegalArgumentException error) {
                    showMotionError(error.getMessage());
                }
            }
            ImGui.endDisabled();
            if (hasSequence) {
                Theme.popButton();
            }
        }
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip(engine.isMovingToMotionStart() ? "Moving to the motion's first pose" : isPlaying ? "Pause Motion" : engine.motionPlaybackHint());
        }

        nextItem();
        if (ImGui.button("[] Stop", 66.0f, ITEM_HEIGHT)) {
            if (motionPlayer != null) {
                motionPlayer.bindJoints(engine.getJoints());
                motionPlayer.stop();
            }
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Stop motion at the current pose");
        }

        nextItem();
        ImBoolean loopBool = new ImBoolean(motionPlayer != null && motionPlayer.isLooping());
        boolean interactionMotion = isInteractionMotion(motionPlayer);
        ImGui.beginDisabled(interactionMotion || engine.hasActiveMotionTask());
        if (ImGui.checkbox("Loop", loopBool)) {
            if (motionPlayer != null) {
                motionPlayer.setLooping(loopBool.get());
            }
        }
        ImGui.endDisabled();
        if (interactionMotion && ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip("Interaction motions run once. Use Play to run the motion again.");
        }

        nextItem();
        renderSegmentedToggle(motionPlayer, isPlaying);
    }

    private static boolean isInteractionMotion(MotionPlayer player) {
        return player != null && player.hasSequence()
                && (player.getSequence().isIncomplete() || !player.getSequence().getEvents().isEmpty());
    }

    private void renderTimeline(float endX) {
        MotionPlayer motionPlayer = engine.getMotionPlayer();
        if (motionPlayer == null || !motionPlayer.hasSequence()) return;

        MotionSequence seq = motionPlayer.getSequence();
        boolean interactionMotion = isInteractionMotion(motionPlayer);
        float duration = Math.max(0.01f, seq.getDurationSeconds());
        float curTime = motionPlayer.getCurrentTime();
        ImFloat timeVal = new ImFloat(curTime);

        nextItem();
        ImGui.setNextItemWidth(Math.max(75.0f, endX - 12.0f - ImGui.getCursorPosX()));
        ImGui.beginDisabled(interactionMotion || engine.hasActiveMotionTask());
        String format = String.format(Locale.ROOT, "%%.1f / %.1fs", duration);
        if (ImGui.sliderFloat("##topTimeline", timeVal.getData(), 0.0f, duration, format, ImGuiSliderFlags.None)) {
            motionPlayer.seek(timeVal.get(), engine.getJoints());
        }
        ImGui.endDisabled();
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            String hint = interactionMotion ? "\nSeeking is disabled while the motion includes object interactions." : "";
            ImGui.setTooltip(String.format("Motion: %s (%.2fs / %.2fs)%s", seq.getName(), curTime, duration, hint));
        }
    }

    private void renderPanelButtons(float startX) {
        nextItem();
        ImGui.setCursorPosX(Math.max(ImGui.getCursorPosX(), startX));
        if (ImGui.button("MCP", 48.0f, ITEM_HEIGHT)) {
            mcpPanel.toggleVisible();
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("MCP connection setup and server test");
        }

        nextItem();
        if (ImGui.button("Scene Objects", 108.0f, ITEM_HEIGHT)) {
            sceneObjectHierarchy.toggleVisible();
        }

        nextItem();

        boolean collisionActive = (collisionPanel != null && collisionPanel.isVisible());
        boolean hasCollisions = (engine.getCollisionWorld() != null && engine.getCollisionWorld().getLastResult().hasCollision());
        int colCount = hasCollisions ? engine.getCollisionWorld().getLastResult().getCollisionCount() : 0;

        if (hasCollisions) {
            Theme.pushButton(Theme.DANGER, Theme.DANGER_HOVER);
        } else if (collisionActive) {
            Theme.pushButton(Theme.ACCENT_SOFT, Theme.ACCENT_SOFT_HOVER);
        }
        String colBtnLabel = hasCollisions ? "Col (" + colCount + ")" : "Collision";
        if (ImGui.button(colBtnLabel, 80.0f, ITEM_HEIGHT)) {
            if (collisionPanel != null) {
                collisionPanel.toggleVisible();
            }
        }
        if (hasCollisions || collisionActive) {
            Theme.popButton();
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip(hasCollisions ? "Collision Alert! " + colCount + " contact(s) detected. Click to view."
                                           : "Collision Detection System: Self-collision & ground contact");
        }

        nextItem();

        boolean bridgeActive = (bridgePanel != null && bridgePanel.isVisible());
        if (bridgeActive) {
            Theme.pushButton(Theme.ACCENT_SOFT, Theme.ACCENT_SOFT_HOVER);
        }
        if (ImGui.button("Sim2Real", 74.0f, ITEM_HEIGHT)) {
            if (bridgePanel != null) {
                bridgePanel.toggleVisible();
            }
        }
        if (bridgeActive) {
            Theme.popButton();
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Sim-to-Real Hardware Bridge");
        }

        nextItem();

        boolean aiActive = (aiPanel != null && aiPanel.isVisible());
        if (aiActive) {
            Theme.pushButton(Theme.ACCENT_SOFT, Theme.ACCENT_SOFT_HOVER);
        }
        if (ImGui.button("AI", 45.0f, ITEM_HEIGHT)) {
            if (aiPanel != null) {
                aiPanel.toggleVisible();
            }
        }
        if (aiActive) {
            Theme.popButton();
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("AI Assistant: Robot control & motion planning");
        }
    }

    private void renderMotionError() {
        if (motionErrorPending) {
            ImGui.openPopup("Motion error");
            motionErrorPending = false;
        }
        if (!ImGui.beginPopup("Motion error")) return;
        ImGui.pushTextWrapPos(360.0f);
        ImGui.textUnformatted(motionError);
        ImGui.popTextWrapPos();
        ImGui.endPopup();
    }

    private void showMotionError(String message) {
        motionError = message;
        motionErrorPending = true;
    }

    private void renderSegmentedToggle(MotionPlayer player, boolean playing) {
        boolean segmented = player != null && player.isSegmentedMotion();
        boolean pausedMidway = player != null && player.hasSequence() && (player.isReplayingEvents()
                || player.isPreviewingIncompleteMotion()
                || player.getCurrentTime() > 0.0f && player.getCurrentTime() < player.getDuration());
        boolean locked = player == null || playing || pausedMidway || engine.hasActiveMotionTask();
        if (segmented) {
            Theme.pushButton(Theme.ACCENT_SOFT, Theme.ACCENT_SOFT_HOVER);
        }
        ImGui.beginDisabled(locked);
        if (ImGui.button("Segmented", 80.0f, ITEM_HEIGHT)) {
            player.setSegmentedMotion(!segmented);
            if (aiPanel != null) {
                aiPanel.getConfig().setSegmentedMotion(player.isSegmentedMotion());
                aiPanel.getConfig().save();
            }
        }
        ImGui.endDisabled();
        if (segmented) Theme.popButton();
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            String hint = "Segmented motion: " + (segmented ? "ON" : "OFF")
                    + "\nOFF: each request runs as one continuous motion.\nON: the arm stops at each keyframe.";
            ImGui.setTooltip(locked ? hint + "\nFinish or stop the current motion to change this." : hint);
        }
    }

    private void chooseMotionFile(MotionPlayer player, boolean save) {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.motion.json")).flip();
            String description = "Motion Files (*.motion.json)";
            String path = save
                    ? TinyFileDialogs.tinyfd_saveFileDialog("Save Motion", "robot.motion.json", filters, description)
                    : TinyFileDialogs.tinyfd_openFileDialog("Load Motion", "", filters, description, false);
            if (path == null || path.isBlank()) return;
            if (save) {
                if (!path.toLowerCase(Locale.ROOT).endsWith(".motion.json")) path += ".motion.json";
                MotionSequenceIO.save(player.getSequence(), Path.of(path));
                savedAt = System.currentTimeMillis();
            } else {
                MotionSequence sequence = MotionSequenceIO.load(Path.of(path));
                player.stop();
                if (aiPanel != null) aiPanel.onExternalControl();
                player.loadSequence(sequence);
            }
        } catch (Exception error) {
            showMotionError("Motion file could not be " + (save ? "saved: " : "loaded: ") + error.getMessage());
        }
    }

    public void openProject() {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();

            String path = TinyFileDialogs.tinyfd_openFileDialog("Load Project", "", filters, "JSON Files (*.json)",
                    false);
            if (path != null && !path.trim().isEmpty()) {
                engine.loadProject(path);
            }
        }
    }

    private void importRobot() {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer filters = stack.mallocPointer(2);
            filters.put(stack.UTF8("*.urdf"));
            filters.put(stack.UTF8("*.xml"));
            filters.flip();

            String path = TinyFileDialogs.tinyfd_openFileDialog("Select URDF / XML Robot File", "", filters,
                    "URDF / XML Robot Files (*.urdf, *.xml)", false);
            if (path != null && !path.trim().isEmpty()) {
                engine.loadUrdf(path);
            }
        }
    }

    public void saveProject() {
        String currentPath = engine.getCurrentProjectPath();
        if (currentPath != null && !currentPath.trim().isEmpty()) {
            engine.saveProject(currentPath);
        } else {
            saveProjectAs();
        }
    }

    public void saveProjectAs() {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();

            String defaultName = engine.getCurrentProjectPath() != null ? engine.getCurrentProjectPath() : "robot.json";
            String path = TinyFileDialogs.tinyfd_saveFileDialog("Save Project As", defaultName, filters,
                    "JSON Files (*.json)");
            if (path != null && !path.trim().isEmpty()) {
                engine.saveProject(path);
            }
        }
    }
}
