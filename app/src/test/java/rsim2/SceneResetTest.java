package rsim2;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import rsim2.core.Engine;
import rsim2.scene.Joint;
import rsim2.scene.ObjectInteractionController;
import rsim2.scene.SceneNode;
import rsim2.scene.SceneSnapshot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SceneResetTest {
    @TempDir Path tempDir;

    private Engine engineWithArm() throws Exception {
        Path urdf = Files.writeString(tempDir.resolve("arm.urdf"), """
                <robot name="arm">
                    <link name="base"/>
                    <link name="tool"/>
                    <joint name="wrist" type="revolute">
                        <parent link="base"/>
                        <child link="tool"/>
                        <axis xyz="0 0 1"/>
                        <limit lower="-1.5" upper="1.5" velocity="2"/>
                    </joint>
                </robot>
                """);
        Engine engine = new Engine();
        engine.loadUrdf(urdf.toString());
        return engine;
    }

    private static SceneNode object(String id, SceneNode parent, float x) {
        SceneNode node = new SceneNode(id);
        node.setRobotPart(false);
        node.getLocalPosition().set(x, 0, 0);
        parent.addChild(node);
        return node;
    }

    @Test void returnsToTheSavedSceneAsOftenAsNeeded() throws Exception {
        Engine engine = engineWithArm();
        SceneNode root = engine.getRootNode();
        Joint wrist = engine.getJoints().getFirst();
        SceneNode cube = object("cube", root, 1);
        SceneNode tray = object("tray", root, 2);
        wrist.setAngle(0.4f);
        wrist.getMotor().setTargetAngleRadians(0.4f);
        List<SceneNode> children = List.copyOf(root.getChildren());
        List<Joint> joints = engine.getJoints();
        assertTrue(engine.saveScene());

        for (int round = 0; round < 2; round++) {
            cube.reparentPreservingWorldTransform(wrist.getChildNode());
            cube.getLocalPosition().set(9, 9, 9);
            cube.getLocalScale().set(3);
            root.removeChild(tray);
            object("extra", root, 5);
            wrist.setAngle(1.2f);
            wrist.getMotor().setTargetAngleRadians(-1f);
            wrist.getMotor().setCurrentVelocity(2);
            wrist.setTargetSpeedRatio(0.2f);
            joints.clear();

            assertTrue(engine.resetScene());
            assertEquals(children, root.getChildren());
            assertSame(root, cube.getParent());
            assertSame(root, tray.getParent());
            assertEquals(new Vector3f(1, 0, 0), cube.getLocalPosition());
            assertEquals(new Vector3f(1), cube.getLocalScale());
            assertSame(joints, engine.getJoints());
            assertEquals(List.of(wrist), joints);
            wrist.getMotor().update(0.016f);
            assertEquals(0.4f, wrist.getCurrentAngleRadians(), 1e-6f);
            assertEquals(1f, wrist.getTargetSpeedRatio());
        }
    }

    @Test void needsASavedSceneAndForgetsItWhenAnotherRobotIsLoaded() throws Exception {
        assertFalse(new Engine().resetScene());
        Engine engine = engineWithArm();
        assertFalse(engine.resetScene());
        assertTrue(engine.saveScene());
        engine.loadUrdf(tempDir.resolve("arm.urdf").toString());
        assertFalse(engine.resetScene());
    }

    @Test void keepsObjectsAddedUnderNewNodesAndRestoresGrips() {
        SceneNode root = new SceneNode("world");
        SceneNode tool = new SceneNode("tool");
        root.addChild(tool);
        SceneNode cube = object("cube", root, 1);
        ObjectInteractionController interactions = new ObjectInteractionController();
        interactions.restoreReplayPoses(root, List.of(new ObjectInteractionController.ReplayPose(cube, tool, 0, root,
                new Vector3f(), cube.getLocalRotation(), new Vector3f(1))));
        assertTrue(interactions.isHeld(cube));
        SceneSnapshot snapshot = new SceneSnapshot(root, List.of(), interactions);

        interactions.release(root, "cube");
        SceneNode group = object("group", root, 3);
        cube.reparentPreservingWorldTransform(group);
        assertFalse(interactions.isHeld(cube));

        assertEquals(List.of(group), snapshot.restore(new ArrayList<>(), interactions));
        assertSame(tool, cube.getParent());
        assertTrue(interactions.isHeld(cube));
        interactions.release(root, "cube");
        assertSame(root, cube.getParent());
    }
}
