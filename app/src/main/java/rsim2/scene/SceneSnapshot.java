package rsim2.scene;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class SceneSnapshot {
    private record NodeState(SceneNode node, List<SceneNode> children, Vector3f position, Quaternionf rotation,
                             Vector3f scale, Float metersPerSceneUnit, boolean physicsStatic, boolean contactAllowed) {}

    private record JointState(Joint joint, float angle, float target, float speedRatio, float acceleration) {}

    private final SceneNode root;
    private final List<NodeState> nodes = new ArrayList<>();
    private final List<JointState> joints = new ArrayList<>();
    private final ObjectInteractionController.HeldState held;

    public SceneSnapshot(SceneNode root, List<Joint> joints, ObjectInteractionController interactions) {
        this.root = root;
        for (SceneNode node : subtree(root)) {
            nodes.add(new NodeState(node, List.copyOf(node.getChildren()), new Vector3f(node.getLocalPosition()),
                    new Quaternionf(node.getLocalRotation()), new Vector3f(node.getLocalScale()),
                    node.getMetersPerSceneUnit(), node.isPhysicsStatic(), node.isRobotContactAllowed()));
        }
        for (Joint joint : joints) {
            MotorController motor = joint.getMotor();
            this.joints.add(new JointState(joint, joint.getCurrentAngleRadians(),
                    motor == null ? 0 : motor.getTargetAngleRadians(), joint.getTargetSpeedRatio(), joint.getAcceleration()));
        }
        held = interactions == null ? null : interactions.heldState();
    }

    public List<SceneNode> restore(List<Joint> liveJoints, ObjectInteractionController interactions) {
        if (interactions != null) interactions.cancelPending();
        Set<SceneNode> added = subtree(root);
        for (NodeState state : nodes) added.remove(state.node());

        liveJoints.clear();
        for (JointState state : joints) {
            Joint joint = state.joint();
            liveJoints.add(joint);
            joint.setAngle(state.angle());
            MotorController motor = joint.getMotor();
            if (motor == null) continue;
            motor.setTargetSpeedRatio(state.speedRatio());
            motor.setAcceleration(state.acceleration());
            motor.setTargetAngleRadians(state.target());
            motor.setCurrentVelocity(0);
        }

        for (SceneNode node : added) {
            node.getChildren().clear();
            node.setParent(null);
        }
        for (NodeState state : nodes) {
            SceneNode node = state.node();
            node.getChildren().clear();
            for (SceneNode child : state.children()) node.addChild(child);
            node.getLocalPosition().set(state.position());
            node.getLocalRotation().set(state.rotation());
            node.getLocalScale().set(state.scale());
            node.setMetersPerSceneUnit(state.metersPerSceneUnit());
            node.setPhysicsStatic(state.physicsStatic());
            node.setRobotContactAllowed(state.contactAllowed());
        }
        if (interactions != null && held != null) interactions.restoreHeldState(held);
        return new ArrayList<>(added);
    }

    private static Set<SceneNode> subtree(SceneNode root) {
        Set<SceneNode> result = Collections.newSetFromMap(new IdentityHashMap<>());
        collect(root, result);
        return result;
    }

    private static void collect(SceneNode node, Set<SceneNode> result) {
        result.add(node);
        for (SceneNode child : node.getChildren()) collect(child, result);
    }
}
