package com.adaa.studio.core;

/**
 * A body pose as 14 joints in a 100 x 200 box (x right, y down). Used to draw the pose
 * outline on Shot Cards and as the semi-transparent guide over the live camera.
 * Joint order: head, neck, lShoulder, rShoulder, lElbow, rElbow, lHand, rHand,
 * lHip, rHip, lKnee, rKnee, lFoot, rFoot ("l" = viewer's left).
 */
public enum Pose {
    STAND_HIP(50,16, 50,32, 38,38, 62,38, 31,60, 72,56, 33,82, 60,74, 44,96, 58,96, 42,136, 60,134, 40,178, 66,176),
    WALK(52,16, 51,32, 40,38, 62,38, 36,60, 68,58, 40,80, 70,78, 45,96, 57,96, 38,134, 62,136, 30,176, 66,178),
    LOOK_BACK(58,16, 52,32, 40,38, 62,36, 35,60, 66,58, 36,82, 64,80, 45,96, 57,96, 40,136, 60,136, 36,178, 64,174),
    POCKETS(50,16, 50,32, 37,38, 63,38, 28,62, 72,62, 40,92, 60,92, 44,96, 56,96, 41,136, 61,136, 38,178, 66,178),
    LEAN_WALL(44,18, 46,34, 35,40, 58,42, 28,62, 66,64, 30,84, 60,86, 44,98, 56,100, 46,138, 52,136, 50,178, 40,176),
    SIT(50,58, 50,74, 38,80, 62,80, 32,100, 70,100, 40,118, 62,116, 44,134, 58,134, 34,128, 70,126, 32,176, 72,176),
    HAIR_TOUCH(50,16, 50,32, 38,38, 62,38, 30,60, 74,20, 36,82, 60,12, 44,96, 58,96, 44,136, 58,136, 46,178, 60,178),
    JUMP(50,16, 50,32, 38,38, 62,38, 28,20, 72,20, 24,2, 76,2, 44,96, 56,96, 34,122, 66,122, 38,150, 62,150),
    CROUCH(50,62, 50,78, 38,84, 62,84, 30,104, 70,104, 40,124, 60,124, 42,134, 58,134, 30,120, 72,122, 36,178, 66,178),
    TWIRL(50,16, 50,32, 38,38, 62,38, 22,46, 78,46, 8,54, 92,54, 44,96, 56,96, 42,136, 60,136, 36,178, 66,176),
    CUFF(50,16, 50,32, 38,38, 62,38, 36,62, 62,62, 50,70, 54,66, 44,96, 56,96, 44,136, 58,136, 42,178, 62,178),
    PROFILE(54,16, 50,32, 42,38, 58,38, 40,60, 60,60, 48,80, 52,80, 46,96, 54,96, 46,136, 56,136, 44,178, 58,178),
    WAVE(50,16, 50,32, 38,38, 62,38, 31,60, 76,26, 34,82, 80,6, 44,96, 56,96, 42,136, 60,136, 40,178, 64,178);

    public static final int JOINTS = 14;
    /** Pairs of joint indices joined by a line. */
    public static final int[] BONES = {
            1, 2, 1, 3, 2, 4, 4, 6, 3, 5, 5, 7,
            2, 8, 3, 9, 8, 9, 8, 10, 10, 12, 9, 11, 11, 13
    };

    private final float[] xy;

    Pose(float... xy) {
        if (xy.length != JOINTS * 2) throw new IllegalStateException(name() + " needs 14 joints");
        this.xy = xy;
    }

    public float x(int joint, boolean mirror) {
        return mirror ? 100f - xy[joint * 2] : xy[joint * 2];
    }

    public float y(int joint) {
        return xy[joint * 2 + 1];
    }

    /** Lowest point of the pose (feet), used to stand figures on a shared ground line. */
    public float bottom() {
        float b = 0;
        for (int j = 0; j < JOINTS; j++) b = Math.max(b, y(j));
        return b;
    }

    /** Where one person stands in a Shot Card's frame. */
    public static final class Figure {
        public final Pose pose;
        public final float cx;     // centre x, 0..1 of the frame width
        public final float scale;  // 1 = full height of the frame, smaller = further back
        public final boolean mirror;

        public Figure(Pose pose, float cx, float scale, boolean mirror) {
            this.pose = pose;
            this.cx = cx;
            this.scale = scale;
            this.mirror = mirror;
        }
    }
}
