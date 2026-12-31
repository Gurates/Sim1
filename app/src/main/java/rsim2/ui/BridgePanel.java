package rsim2.ui;

import imgui.ImGui;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiTableFlags;
import imgui.flag.ImGuiTreeNodeFlags;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImBoolean;
import imgui.type.ImInt;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import rsim2.bridge.BridgeManager;
import rsim2.bridge.FirmataBridge;
import rsim2.motion.MotionPlayer;
import rsim2.motion.MotionSequence;
import rsim2.scene.Joint;
import rsim2.scene.ServoCalibration;
import rsim2.scene.ServoMapping;
import rsim2.scene.ServoOutput;
import rsim2.telemetry.TrajectoryExporter;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import static org.lwjgl.system.MemoryStack.stackPush;

public class BridgePanel {
    private static final int EXPORT_RATE_HZ = 50;
    private static final String[] WIRING_LABELS = {"Board pins (no driver)", "PCA9685 servo driver"};
    private static final float[] ZERO_ANGLES = {90.0f, 0.0f};

    private boolean visible = false;
    private final ImBoolean isOpen = new ImBoolean(false);

    private final MotionPlayer motionPlayer;
    private List<Joint> joints;
    private String statusMessage = "";
    private List<String> serialPorts;
    private String selectedPort = "";
    private String firmataMessage = "";
    private final ImInt wiringAddress = new ImInt();

    public BridgePanel(MotionPlayer motionPlayer) {
        this(motionPlayer, null);
    }

    public BridgePanel(MotionPlayer motionPlayer, List<Joint> joints) {
        this.motionPlayer = motionPlayer;
        this.joints = joints;
    }

    public void setJoints(List<Joint> joints) {
        this.joints = joints;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
        this.isOpen.set(visible);
    }

    public void toggleVisible() {
        setVisible(!visible);
    }

    public void render() {
        if (!visible) return;

        float height = Math.min(700.0f, ImGui.getIO().getDisplaySizeY() - 80.0f - StatusBar.HEIGHT);
        ImGui.setNextWindowSize(410.0f, height, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowSizeConstraints(325.0f, 270.0f, Float.MAX_VALUE, Float.MAX_VALUE);
        if (ImGui.begin("Sim2Real", isOpen, ImGuiWindowFlags.NoCollapse)) {
            renderServoWiring();
            ImGui.spacing();
            ImGui.separator();
            ImGui.spacing();
            renderServoZero();
            ImGui.spacing();
            ImGui.separator();
            ImGui.spacing();
            renderFirmata();
            ImGui.spacing();
            ImGui.separator();
            ImGui.spacing();
            renderExportButtons();
        }
        ImGui.end();
        visible = isOpen.get();
    }

    private void renderServoWiring() {
        ImGui.text("Servo wiring");
        boolean hasJoints = joints != null && !joints.isEmpty();
        boolean streaming = BridgeManager.getInstance().isLiveSyncEnabled();
        ServoOutput output = ServoMapping.robotOutput(joints);
        int address = ServoMapping.robotI2cAddress(joints);

        ImGui.beginDisabled(!hasJoints || streaming);
        ImGui.setNextItemWidth(200.0f);
        String preview = output == null ? "Mixed (set per joint)" : WIRING_LABELS[output.ordinal()];
        if (ImGui.beginCombo("##servoWiring", preview)) {
            for (ServoOutput option : ServoOutput.values()) {
                if (ImGui.selectable(WIRING_LABELS[option.ordinal()], option == output)) {
                    int target = address != -1 ? address : ServoMapping.PCA9685_DEFAULT_ADDRESS;
                    ServoMapping.applyToRobot(joints, option, target);
                }
            }
            ImGui.endCombo();
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Applies to every joint of this robot. Mixed wiring can be set per joint in the Inspector.");
        }

        if (output == ServoOutput.PCA9685) {
            ImGui.sameLine();
            ImGui.setNextItemWidth(80.0f);
            wiringAddress.set(Math.max(0, InspectorPanel.I2C_ADDRESSES.indexOf(address)));
            if (ImGui.combo("I2C##servoWiringAddress", wiringAddress, InspectorPanel.I2C_ADDRESS_LABELS)) {
                ServoMapping.applyToRobot(joints, ServoOutput.PCA9685, InspectorPanel.I2C_ADDRESSES.get(wiringAddress.get()));
            }
            if (ImGui.isItemHovered()) {
                ImGui.setTooltip("0x40 unless the address jumpers (A0-A5) on the board are soldered.");
            }
        }
        ImGui.endDisabled();

        if (!hasJoints) {
            ImGui.textDisabled("Load a robot to set its servo wiring.");
        } else if (output == ServoOutput.PCA9685) {
            ImGui.textWrapped("Inspector pin numbers are PCA9685 channels (0-15). Connect the board to SDA/SCL "
                    + "and power the servos from its V+ terminal.");
        } else if (output == ServoOutput.DIRECT_PIN) {
            ImGui.textDisabled("Servo signal wires go straight to board pins.");
        }
        if (streaming) ImGui.textDisabled("Stop live sync to change the wiring or servo zero.");
    }

    private void renderServoZero() {
        List<Joint> servoJoints = ServoMapping.movable(joints);
        Float angle = ServoMapping.robotZeroAngle(joints);
        boolean customPose = ServoMapping.hasCustomZeroPose(joints);

        ImGui.text("Servo zero");
        ImGui.beginDisabled(servoJoints.isEmpty() || BridgeManager.getInstance().isLiveSyncEnabled());
        ImGui.setNextItemWidth(200.0f);
        if (ImGui.beginCombo("##servoZero", angle == null ? "Mixed (set per joint)" : zeroLabel(angle))) {
            for (float option : ZERO_ANGLES) {
                if (ImGui.selectable(zeroLabel(option), angle != null && angle == option)) {
                    ServoMapping.setRobotZeroAngle(joints, option);
                }
            }
            ImGui.endCombo();
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Choose 0 deg if the servos start at 0, or 90 deg if they were mounted at their center.\n"
                    + "Applies to every joint. Single joints can be changed in the Inspector.");
        }

        if (ImGui.button("Use Current Pose")) ServoMapping.useCurrentPoseAsZero(joints);
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Use this if the real robot looks different while its servos are at the angle above.\n"
                    + "Pose the simulated robot like the real one first, then click.");
        }
        ImGui.sameLine();
        ImGui.beginDisabled(!customPose);
        if (ImGui.button("Use 0 deg Pose")) ServoMapping.resetZeroPose(joints);
        ImGui.endDisabled();
        ImGui.endDisabled();
        ImGui.textWrapped("The real servos must be at this angle when "
                + (customPose ? "the simulated robot is in the captured pose." : "every simulated joint is at 0 deg."));

        if (!servoJoints.isEmpty() && Theme.section("Servo angles (deg)", ImGuiTreeNodeFlags.DefaultOpen)) {
            renderServoAngles(servoJoints);
        }
    }

    private static String zeroLabel(float angle) {
        if (angle == 90) return "90 deg (servo center)";
        return angle == 0 ? "0 deg (servo start)" : String.format(Locale.ROOT, "%.1f deg", angle);
    }

    private static void renderServoAngles(List<Joint> servoJoints) {
        if (!ImGui.beginTable("##servoAngles", 5, ImGuiTableFlags.BordersInnerH | ImGuiTableFlags.SizingStretchProp)) return;
        for (String column : new String[]{"Joint", "Output", "Sim", "Servo", "Sim range"}) ImGui.tableSetupColumn(column);
        ImGui.tableHeadersRow();
        for (Joint joint : servoJoints) {
            ServoCalibration calibration = ServoCalibration.of(joint);
            double angle = Math.toDegrees(joint.getCommandedAngleRadians());
            ImGui.tableNextColumn();
            ImGui.text(joint.getId());
            ImGui.tableNextColumn();
            ImGui.text(joint.getPin() < 0 ? "-" : (joint.getServoOutput() == ServoOutput.PCA9685 ? "Ch " : "Pin ") + joint.getPin());
            ImGui.tableNextColumn();
            ImGui.text(oneDecimal(angle));
            ImGui.tableNextColumn();
            if (calibration.reaches(angle)) ImGui.text(oneDecimal(calibration.toCentidegrees(angle) / 100.0));
            else ImGui.textColored(Theme.DANGER_TEXT, oneDecimal(calibration.toServo(angle)));
            ImGui.tableNextColumn();
            ImGui.text(calibration.describeReach(joint));
        }
        ImGui.endTable();
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", Math.round(value * 10) / 10.0);
    }

    private void renderFirmata() {
        BridgeManager manager = BridgeManager.getInstance();
        FirmataBridge firmata = manager.getFirmataBridge();
        FirmataBridge.ConnectionState state = firmata.getConnectionState();
        boolean disconnected = state == FirmataBridge.ConnectionState.DISCONNECTED;
        boolean connected = state == FirmataBridge.ConnectionState.CONNECTED;
        boolean streaming = connected && manager.isLiveSyncEnabled();
        boolean stopped = manager.getSafetyFilter().isEmergencyStopActive();

        ImGui.text("Firmata live sync");
        if (serialPorts == null) refreshSerialPorts();
        ImGui.beginDisabled(!disconnected);
        ImGui.setNextItemWidth(130.0f);
        String preview = serialPorts.isEmpty() ? "No ports found" : "Select port";
        if (ImGui.beginCombo("##firmataPort", selectedPort.isEmpty() ? preview : selectedPort)) {
            for (String port : serialPorts) {
                if (ImGui.selectable(port, port.equals(selectedPort))) selectedPort = port;
            }
            ImGui.endCombo();
        }
        ImGui.sameLine();
        if (ImGui.button("Refresh Ports")) refreshSerialPorts();
        ImGui.endDisabled();

        ImGui.beginDisabled(state == FirmataBridge.ConnectionState.DISCONNECTING || (disconnected && selectedPort.isEmpty()));
        if (ImGui.button(disconnected ? "Connect" : "Disconnect")) {
            firmataMessage = "";
            if (disconnected) manager.connectFirmata(selectedPort);
            else firmata.disconnect();
        }
        ImGui.endDisabled();
        ImGui.sameLine();
        ImGui.text(switch (state) {
            case DISCONNECTED -> "Disconnected";
            case CONNECTING -> "Connecting to StandardFirmata...";
            case CONNECTED -> streaming ? "Streaming" : "Connected";
            case DISCONNECTING -> "Disconnecting...";
        });

        ImGui.beginDisabled(!connected || stopped);
        if (ImGui.button(streaming ? "Stop Live Sync" : "Start Live Sync")) {
            firmataMessage = "";
            try {
                manager.setLiveSyncEnabled(!streaming);
            } catch (IllegalArgumentException error) {
                firmataMessage = error.getMessage();
            }
        }
        ImGui.endDisabled();
        ImGui.sameLine();
        ImGui.beginDisabled(!connected && !stopped);
        if (ImGui.button(stopped ? "Reset E-stop" : "E-stop")) {
            firmataMessage = "";
            if (stopped) manager.resetEmergencyStop();
            else manager.triggerEmergencyStop();
        }
        ImGui.endDisabled();

        String error = firmataMessage.isEmpty() ? firmata.getStats().getLastError() : firmataMessage;
        if (!error.isEmpty()) ImGui.textWrapped(error);
        if (stopped) ImGui.textWrapped("E-stop active. Live sync requires a manual restart.");
        if (disconnected) {
            ImGui.textWrapped("Upload StandardFirmata (57600 baud) and assign servo pins or channels in the Inspector.");
        } else if (connected) {
            ImGui.textWrapped("Live sync starts at the current pose. Servos can hold their last target after a stop.");
        }
    }

    private void refreshSerialPorts() {
        firmataMessage = "";
        try {
            serialPorts = FirmataBridge.serialPortNames();
        } catch (RuntimeException | LinkageError error) {
            serialPorts = List.of();
            firmataMessage = "Could not list serial ports. " + error.getMessage();
        }
        if (!serialPorts.contains(selectedPort)) {
            selectedPort = serialPorts.size() == 1 ? serialPorts.getFirst() : "";
        }
    }

    private void renderExportButtons() {
        MotionSequence sequence = motionPlayer == null ? null : motionPlayer.getSequence();
        boolean ready = sequence != null && !sequence.isIncomplete()
                && sequence.getKeyframes().stream().anyMatch(frame -> !frame.getJointAnglesDegrees().isEmpty());
        float speed = ready ? motionPlayer.getPlaybackSpeed() : 1.0f;

        ImGui.beginDisabled(!ready);
        exportButton("Export Arduino Sketch (.ino)", "ino",
                () -> TrajectoryExporter.toArduinoSketch(sequence, joints, EXPORT_RATE_HZ, speed));
        exportButton("Export Arduino Header (.h)", "h",
                () -> TrajectoryExporter.toArduinoHeader(sequence, joints, EXPORT_RATE_HZ, speed));
        exportButton("Export Raspberry Pi Script (.py)", "py",
                () -> TrajectoryExporter.toPythonScript(sequence, joints, EXPORT_RATE_HZ, speed));
        ImGui.endDisabled();

        if (!ready) {
            ImGui.textWrapped("Load or finish recording a motion to export code.");
        } else if (!statusMessage.isEmpty()) {
            ImGui.textWrapped(statusMessage);
        }
        if (ready && !sequence.getEvents().isEmpty()) {
            ImGui.textWrapped("Exports joint motion only. Scene object capture/release events are not exported.");
        }
    }

    private void exportButton(String label, String extension, Supplier<String> generateCode) {
        if (!ImGui.button(label, -1.0f, 0.0f)) return;

        statusMessage = "";
        try {
            saveCode(extension, generateCode.get());
        } catch (IllegalArgumentException error) {
            statusMessage = error.getMessage();
        }
    }

    private void saveCode(String extension, String code) {
        String suffix = "." + extension;
        try (MemoryStack stack = stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*" + suffix)).flip();
            String path = TinyFileDialogs.tinyfd_saveFileDialog(
                    "Export Code", "robot_trajectory" + suffix, filters, "*" + suffix);
            if (path == null || path.isBlank()) return;

            if (!path.toLowerCase(Locale.ROOT).endsWith(suffix)) path += suffix;
            statusMessage = TrajectoryExporter.saveToFile(code, path)
                    ? "Saved: " + path
                    : "Could not save: " + path;
        }
    }
}
