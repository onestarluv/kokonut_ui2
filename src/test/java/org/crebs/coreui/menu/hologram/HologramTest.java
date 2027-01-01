package org.crebs.coreui.menu.hologram;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

/** 판 그림·자리 표(tools/hologram_art.py)와 손 자세. */
class HologramTest {
    private static final File PACK = new File("src/main/resources/resource-pack/assets/coreui");

    /** 뼈를 차례로 이어 구한 손끝 (yaw 0). */
    private static Vector3f fingertip(HandPose pose) {
        var shoulder = new Vector3f(HandPose.SHOULDER).sub(HandPose.CHEST).rotate(pose.joint("pc_chest")).add(HandPose.CHEST);
        return shoulder.add(new Vector3f(0, -HandPose.UPPER, 0).rotate(pose.joint("pra_right_arm")))
                .add(new Vector3f(0, -HandPose.FORE, 0).rotate(pose.joint("prfa_right_forearm")));
    }

    @Test
    void everyScreenHasItsPanel() {
        for (String kind : HologramPanels.menus().values()) assertTrue(HologramPanels.kinds().contains(kind), kind);
        for (String type : ("WORKBENCH CHEST ENDER_CHEST SHULKER_BOX BARREL FURNACE BLAST_FURNACE SMOKER ANVIL SMITHING STONECUTTER GRINDSTONE LOOM "
                + "CARTOGRAPHY BREWING ENCHANTING HOPPER DISPENSER DROPPER CRAFTER MERCHANT LECTERN").split(" ")) {
            String kind = HologramPanels.ofInventory(type, 27);
            assertTrue(HologramPanels.kinds().contains(kind), type + " " + kind);
        }
        for (int size = 9; size <= 54; size += 9) {
            String kind = HologramPanels.ofInventory("CHEST", size);
            for (int slot = 0; slot < size; slot++) assertNotNull(HologramPanels.spot(kind, "" + slot), kind + " " + slot);
        }
        assertNull(HologramPanels.ofInventory("CRAFTING", 5));
        for (String kind : HologramPanels.kinds())
            for (String file : new String[]{"items/ui_hologram/" + kind + ".json", "models/item/ui_hologram/" + kind + ".json", "textures/item/ui_hologram/" + kind + ".png"})
                assertTrue(new File(PACK, file).isFile(), file);
    }

    /** Nexo 1.29.1 은 텍스처를 객체로 적은 모델을 다시 쓰지 못하고 팩 만들기를 멈춘다. */
    @Test
    void nexoCanWriteTheModels() throws Exception {
        for (File file : new File(PACK, "models/item/ui_hologram").listFiles())
            assertTrue(java.nio.file.Files.readString(file.toPath()).startsWith("{\"textures\": {\"0\": \"coreui:item/ui_hologram/"), file.getName());
    }

    @Test
    void theHandTouchesTheCellItPicks() {
        float worst = 0;
        String where = "";
        for (int x = 7; x <= 59; x += 4)
            for (int y = 5; y <= 40; y += 5) {
                var cell = HandPose.touch(x, y);
                var pose = HandPose.of(0, cell);
                float miss = fingertip(pose).distance(cell);
                // 손이 판을 뚫지 않고, 닿은 것처럼 보일 만큼 가깝다
                var normal = new Vector3f(0, 0, 1).rotateX(HandPose.LEAN);
                float gap = new Vector3f(HandPose.point(x, y, 0)).sub(cell).dot(normal) - HandPose.edge(pose, normal);
                assertTrue(gap > -.01f && gap < .03f, "gap " + gap + " at " + x + "," + y);
                if (miss > worst) {
                    worst = miss;
                    where = x + "," + y;
                }
            }
        assertTrue(worst < .02f, "misses by " + worst + " at " + where);
    }

    /** 짚는 동안 팔꿈치가 어깨 아래로 처지지 않는다. */
    @Test
    void theElbowStaysUp() {
        for (float[] c : new float[][]{{13, 15}, {32, 15}, {51, 15}, {13, 33}, {32, 33}, {51, 33}}) {
            var pose = HandPose.of(0, HandPose.touch(c[0], c[1]));
            float drop = -new Vector3f(0, -HandPose.UPPER, 0).rotate(pose.joint("pra_right_arm")).y;
            assertTrue(drop < .19f, "elbow drops " + drop + " at " + c[0] + "," + c[1]);
        }
    }

    @Test
    void theArmHangsAtRest() {
        var tip = fingertip(HandPose.of(0, HandPose.rest()));
        assertTrue(tip.distance(HandPose.rest()) < .05f, tip.toString());
    }

    /** 판의 디스플레이와 손이 쓰는 좌표가 같은 곳을 가리킨다 (아이템 디스플레이는 모델을 y축으로 반 바퀴 돌려 그린다). */
    @Test
    void thePanelIsWhereTheHandPoints() {
        for (float yaw : new float[]{0, 90, -135}) {
            var t = UiHologram.transform(yaw, HandPose.point(32, 22, 0), 64 / HandPose.PIXELS, 44 / HandPose.PIXELS, 1);
            // 모델의 왼쪽 위 (남쪽 면에서 볼 때)
            var corner = new Vector3f(-.5f, .5f, 0).rotateY((float) Math.PI).mul(t.getScale()).rotate(t.getLeftRotation()).add(t.getTranslation());
            var expected = HandPose.point(0, 0, 0).rotate(new Quaternionf().rotateY(HandPose.rad(-yaw)));
            assertTrue(corner.distance(expected) < 1e-4f, yaw + ": " + corner + " " + expected);
        }
    }

    @Test
    void turningWrapsAround() {
        assertFalse(UiHologram.turned(180, -180));
        assertTrue(UiHologram.turned(10, 12));
    }

    @Test
    void casinoGamesHaveNoPanel() {
        assertFalse(HologramPanels.shown("kokonut-casino"));
        assertTrue(HologramPanels.menus().keySet().stream().allMatch(HologramPanels::shown));
    }
}
