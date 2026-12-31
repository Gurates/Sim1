package rsim2.scene;

import java.util.Locale;

/** The servo stands at {@code servoDegrees} while the simulated joint is at {@code poseDegrees}. */
public record ServoCalibration(double servoDegrees, double poseDegrees, boolean inverted) {
    public static final double CENTER_DEGREES = 90;
    private static final double TRAVEL_DEGREES = 180;
    private static final double TOLERANCE_DEGREES = 1;

    public static ServoCalibration of(Joint joint) {
        return new ServoCalibration(CENTER_DEGREES + joint.getZeroOffsetDeg(), joint.getZeroPoseDeg(), joint.isInverted());
    }

    public double toServo(double simulationDegrees) {
        double turn = simulationDegrees - poseDegrees;
        return servoDegrees + (inverted ? -turn : turn);
    }

    public boolean reaches(double simulationDegrees) {
        double angle = toServo(simulationDegrees);
        return angle >= -TOLERANCE_DEGREES && angle <= TRAVEL_DEGREES + TOLERANCE_DEGREES;
    }

    public int toCentidegrees(double simulationDegrees) {
        return (int) Math.round(Math.clamp(toServo(simulationDegrees), 0, TRAVEL_DEGREES) * 100);
    }

    public String describeReach(Joint joint) {
        double below = inverted ? TRAVEL_DEGREES - servoDegrees : servoDegrees;
        double lowest = Math.max(poseDegrees - below, Math.toDegrees(joint.getMinLimit()));
        double highest = Math.min(poseDegrees - below + TRAVEL_DEGREES, Math.toDegrees(joint.getMaxLimit()));
        return lowest > highest ? "none" : String.format(Locale.ROOT, "%d to %d", Math.round(lowest), Math.round(highest));
    }

    public String describeMiss(Joint joint, double simulationDegrees) {
        return String.format(Locale.ROOT, "%s maps to %.2f servo degrees, outside 0-180. Joint angles the servo can reach: %s.",
                joint.getId(), toServo(simulationDegrees), describeReach(joint));
    }
}
