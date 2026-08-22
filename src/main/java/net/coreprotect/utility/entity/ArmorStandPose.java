package net.coreprotect.utility.entity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.entity.ArmorStand;
import org.bukkit.util.EulerAngle;

public final class ArmorStandPose {

    private static final String TYPE_KEY = "nekoprotect:armor_stand_pose";
    private static final String LEGACY_TYPE_KEY = "annaprotect:armor_stand_pose";
    private static final String ANGLES_KEY = "angles";
    private static final int FORMAT_VERSION = 1;
    private static final int POSE_COUNT = 6;
    private static final int VALUES_PER_POSE = 3;

    private ArmorStandPose() {
        throw new IllegalStateException("Utility class");
    }

    public static List<Object> capture(ArmorStand armorStand) {
        return encode(
                armorStand.getHeadPose(),
                armorStand.getBodyPose(),
                armorStand.getLeftArmPose(),
                armorStand.getRightArmPose(),
                armorStand.getLeftLegPose(),
                armorStand.getRightLegPose());
    }

    public static boolean apply(ArmorStand armorStand, List<?> metadata) {
        EulerAngle[] poses = decode(metadata);
        if (poses == null) {
            return false;
        }

        armorStand.setHeadPose(poses[0]);
        armorStand.setBodyPose(poses[1]);
        armorStand.setLeftArmPose(poses[2]);
        armorStand.setRightArmPose(poses[3]);
        armorStand.setLeftLegPose(poses[4]);
        armorStand.setRightLegPose(poses[5]);
        return true;
    }

    static List<Object> encode(EulerAngle... poses) {
        if (poses == null || poses.length != POSE_COUNT) {
            throw new IllegalArgumentException("An armor stand pose requires six body-part angles");
        }

        List<Double> values = new ArrayList<>(POSE_COUNT * VALUES_PER_POSE);
        for (EulerAngle pose : poses) {
            if (pose == null) {
                throw new IllegalArgumentException("Armor stand pose angles cannot be null");
            }
            values.add(pose.getX());
            values.add(pose.getY());
            values.add(pose.getZ());
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put(TYPE_KEY, FORMAT_VERSION);
        snapshot.put(ANGLES_KEY, values);
        List<Object> metadata = new ArrayList<>(1);
        metadata.add(snapshot);
        return metadata;
    }

    static EulerAngle[] decode(List<?> metadata) {
        if (metadata == null) {
            return null;
        }

        for (Object value : metadata) {
            if (!(value instanceof Map<?, ?>)) {
                continue;
            }

            Map<?, ?> snapshot = (Map<?, ?>) value;
            Object version = snapshot.containsKey(TYPE_KEY) ? snapshot.get(TYPE_KEY) : snapshot.get(LEGACY_TYPE_KEY);
            Object encodedAngles = snapshot.get(ANGLES_KEY);
            if (!(version instanceof Number) || ((Number) version).intValue() != FORMAT_VERSION || !(encodedAngles instanceof List<?>)) {
                continue;
            }

            List<?> angles = (List<?>) encodedAngles;
            if (angles.size() != POSE_COUNT * VALUES_PER_POSE) {
                return null;
            }

            EulerAngle[] poses = new EulerAngle[POSE_COUNT];
            for (int index = 0; index < POSE_COUNT; index++) {
                Double x = finiteDouble(angles.get(index * VALUES_PER_POSE));
                Double y = finiteDouble(angles.get(index * VALUES_PER_POSE + 1));
                Double z = finiteDouble(angles.get(index * VALUES_PER_POSE + 2));
                if (x == null || y == null || z == null) {
                    return null;
                }
                poses[index] = new EulerAngle(x, y, z);
            }
            return poses;
        }
        return null;
    }

    private static Double finiteDouble(Object value) {
        if (!(value instanceof Number)) {
            return null;
        }
        double result = ((Number) value).doubleValue();
        return Double.isFinite(result) ? result : null;
    }
}
