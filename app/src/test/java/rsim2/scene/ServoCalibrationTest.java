package rsim2.scene;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServoCalibrationTest {
    @Test
    void servoFollowsTheSimulatedAngleFromItsZero() {
        Joint shoulder = joint("shoulder", -110, 110);
        assertEquals(110, ServoCalibration.of(shoulder).toServo(20), 1e-6);

        ServoMapping.setZeroAngle(shoulder, 0);
        assertEquals(0, ServoCalibration.of(shoulder).toServo(0), 1e-6);
        assertEquals(20, ServoCalibration.of(shoulder).toServo(20), 1e-6);

        ServoMapping.setZeroAngle(shoulder, 180);
        shoulder.setInverted(true);
        assertEquals(160, ServoCalibration.of(shoulder).toServo(20), 1e-6);
    }

    @Test
    void reversingAJointKeepsTheServoStillInTheZeroPose() {
        Joint elbow = joint("elbow", -90, 90);
        ServoMapping.setZeroAngle(elbow, 30);
        elbow.setZeroPoseDeg(-45);
        assertEquals(30, ServoCalibration.of(elbow).toServo(-45), 1e-6);
        assertEquals(50, ServoCalibration.of(elbow).toServo(-25), 1e-6);

        elbow.setInverted(true);
        assertEquals(30, ServoCalibration.of(elbow).toServo(-45), 1e-6);
        assertEquals(10, ServoCalibration.of(elbow).toServo(-25), 1e-6);
    }

    @Test
    void reportsTheJointAnglesTheServoCanReach() {
        Joint shoulder = joint("shoulder", -110, 110);
        assertEquals("-90 to 90", ServoCalibration.of(shoulder).describeReach(shoulder));
        ServoMapping.setZeroAngle(shoulder, 0);
        assertEquals("0 to 110", ServoCalibration.of(shoulder).describeReach(shoulder));
        shoulder.setInverted(true);
        assertEquals("-110 to 0", ServoCalibration.of(shoulder).describeReach(shoulder));
        shoulder.setInverted(false);
        shoulder.setZeroPoseDeg(-100);
        assertEquals("-100 to 80", ServoCalibration.of(shoulder).describeReach(shoulder));
        shoulder.setZeroPoseDeg(150);
        assertEquals("none", ServoCalibration.of(shoulder).describeReach(shoulder));
    }

    @Test
    void smallTrackingErrorsAtTheEndOfTravelAreClampedInsteadOfRejected() {
        ServoCalibration start = new ServoCalibration(0, 0, false);
        assertTrue(start.reaches(-0.02));
        assertEquals(0, start.toCentidegrees(-0.02));
        assertEquals(18000, start.toCentidegrees(180.5));
        assertFalse(start.reaches(-1.5));
        assertFalse(start.reaches(181.5));
        assertFalse(start.reaches(Double.NaN));
    }

    @Test
    void servoZeroAppliesToEveryMovableJoint() {
        Joint shoulder = joint("shoulder", -110, 110), elbow = joint("elbow", -90, 90);
        Joint mount = new Joint("mount", null, null, JointType.FIXED, null);
        List<Joint> robot = List.of(shoulder, elbow, mount);
        assertEquals(90f, ServoMapping.robotZeroAngle(robot));
        assertEquals(90f, ServoMapping.robotZeroAngle(null));

        ServoMapping.setRobotZeroAngle(robot, 0);
        assertEquals(0f, ServoMapping.robotZeroAngle(robot));
        assertEquals(0f, mount.getZeroOffsetDeg());
        ServoMapping.setZeroAngle(elbow, 12);
        assertNull(ServoMapping.robotZeroAngle(robot));

        shoulder.setAngle((float) Math.toRadians(-44.98));
        elbow.setAngle((float) Math.toRadians(-0.02));
        assertFalse(ServoMapping.hasCustomZeroPose(robot));
        ServoMapping.useCurrentPoseAsZero(robot);
        assertTrue(ServoMapping.hasCustomZeroPose(robot));
        assertEquals(-45f, shoulder.getZeroPoseDeg());
        assertEquals(0f, elbow.getZeroPoseDeg());
        ServoMapping.resetZeroPose(robot);
        assertFalse(ServoMapping.hasCustomZeroPose(robot));
    }

    private static Joint joint(String name, float min, float max) {
        return new Joint(name, null, null, JointType.REVOLUTE, null, (float) Math.toRadians(min), (float) Math.toRadians(max), 2);
    }
}
