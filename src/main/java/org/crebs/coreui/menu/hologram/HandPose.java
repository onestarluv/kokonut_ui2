package org.crebs.coreui.menu.hologram;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * 홀로그램 판의 자리와, 그 판을 짚는 플레이어 모델({@code kokonut-model/ui_user.bbmodel})의 한 틱 자세.
 * 좌표는 Kokonut_Model 과 같다: yaw 0 에서 앞이 +z, 왼쪽이 +x, 발밑이 0, 단위는 칸.
 * 뼈의 회전은 "몸 전체 회전 {@link #body} x 그 뼈의 회전 {@link #joints}" 이다 (Kokonut_Riding 의 RiderPose 와 같은 방식).
 * 모델 렌더 스레드로 넘기므로 만든 뒤에는 바꾸지 않는다.
 */
record HandPose(Quaternionf body, Map<String, Quaternionf> joints) {
    /** 판 그림의 크기(px)와 한 칸에 들어가는 px. 판의 모든 칸에 오른손이 닿는 크기와 자리다 (HologramTest). */
    static final int PANEL_W = 64, PANEL_H = 44;
    static final float PIXELS = 88, LEAN = .1f;
    static final Vector3f CENTER = new Vector3f(-.1f, 1.36f, .68f);

    /** 모델의 뼈 자리 (Blockbench 원점 / 16, 앞뒤·좌우 뒤집음). */
    static final Vector3f CHEST = new Vector3f(0, 18.75f / 16, 0), SHOULDER = new Vector3f(-5f / 16, 22f / 16, 0);
    static final float UPPER = 5.5f / 16, FORE = 5.25f / 16;
    /** 팔 두께의 절반. */
    private static final float HALF = 1.875f / 16;
    private static final Quaternionf NONE = new Quaternionf();

    Quaternionf joint(String bone) { return joints.getOrDefault(bone, NONE); }

    /** 판의 (px, py) 자리. {@code back} 칸만큼 쓰는 사람 쪽으로 떨어진 점. */
    static Vector3f point(float px, float py, float back) {
        float x = (px - PANEL_W / 2f) / PIXELS, y = (PANEL_H / 2f - py) / PIXELS;
        return new Vector3f(-x, y, -back).rotateX(LEAN).add(CENTER);
    }

    /** 판의 (px, py) 자리에 막 닿은 손끝. 팔에 두께가 있어 비스듬히 뻗으면 모서리가 먼저 닿으므로 그만큼 떨어진다. */
    static Vector3f touch(float px, float py) {
        var normal = new Vector3f(0, 0, 1).rotateX(LEAN);
        float back = .08f;
        for (int i = 0; i < 8; i++) back = edge(of(0, point(px, py, back)), normal) + .005f;
        return point(px, py, back);
    }

    /** 손끝 모서리가 손끝 가운데보다 {@code normal} 쪽으로 나온 길이. */
    static float edge(HandPose pose, Vector3f normal) {
        var fore = pose.joint("prfa_right_forearm");
        return HALF * (Math.abs(new Vector3f(1, 0, 0).rotate(fore).dot(normal)) + Math.abs(new Vector3f(0, 0, 1).rotate(fore).dot(normal)));
    }

    /** 팔을 내린 손끝. */
    static Vector3f rest() { return new Vector3f(SHOULDER).sub(0, UPPER + FORE - .003f, 0); }

    /** 오른손 끝이 {@code hand} 로 가는 자세. 팔이 닿지 않으면 그쪽으로 끝까지 뻗는다. */
    static HandPose of(float yaw, Vector3f hand) {
        float lift = Math.clamp(hand.z / .3f, 0, 1);
        // 왼쪽 칸을 짚을수록 오른쪽 어깨를 앞으로 낸다
        var chest = new Quaternionf().rotateY(rad(lift * Math.clamp(16 + 110 * hand.x, 0, 50)));
        var shoulder = new Vector3f(SHOULDER).sub(CHEST).rotate(chest).add(CHEST);
        var to = new Vector3f(hand).sub(shoulder);
        float reach = Math.clamp(to.length(), .08f, UPPER + FORE - .002f);
        if (to.lengthSquared() < 1e-6f) to.set(0, -1, 0);
        to.normalize();
        // 팔꿈치는 바깥으로 굽는다. 판이 팔 길이만큼 떨어져 있어 거의 편 팔이다 (아래로 굽으면 팔이 처져 보인다)
        float along = (UPPER * UPPER - FORE * FORE + reach * reach) / (2 * reach);
        float out = (float) Math.sqrt(Math.max(0, UPPER * UPPER - along * along));
        var bend = new Vector3f(-1, -.25f, -.1f);
        bend.sub(new Vector3f(to).mul(bend.dot(to))).normalize();
        var elbow = new Vector3f(to).mul(along).add(bend.mul(out));
        var upper = aim(new Vector3f(elbow));
        var fore = aim(new Vector3f(to).mul(reach).sub(elbow));

        var joints = new HashMap<String, Quaternionf>();
        joints.put("pc_chest", chest);
        joints.put("cape_cape", chest);
        joints.put("pla_left_arm", chest);
        joints.put("plfa_left_forearm", chest);
        joints.put("pra_right_arm", upper);
        joints.put("prfa_right_forearm", fore);
        joints.put("h_ph_head", new Quaternionf().rotateY(rad(lift * 14 * hand.x)).rotateX(rad(lift * 20)));
        return new HandPose(new Quaternionf().rotateY(rad(-yaw)), Map.copyOf(joints));
    }

    /** 아래로 늘어진 마디를 {@code direction} 으로 돌린다. 옆면은 되도록 옆을 본다. */
    private static Quaternionf aim(Vector3f direction) {
        var y = direction.normalize().negate();
        var x = new Vector3f(1, 0, 0);
        x.sub(new Vector3f(y).mul(x.dot(y)));
        if (x.lengthSquared() < 1e-4f) x.set(0, 0, 1);
        x.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
    }

    static float rad(double degrees) { return (float) Math.toRadians(degrees); }
}
