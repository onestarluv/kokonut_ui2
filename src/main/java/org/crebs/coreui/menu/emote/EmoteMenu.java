package org.crebs.coreui.menu.emote;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.render.HoverFrame;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.style.ThemeColour;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 감정표현 휠: {@code /감정표현} 또는 G 키(빠른 동작, {@link EmoteQuickAction} 이 데이터팩으로 등록하고
 * {@link EmoteDialogSwap} 이 접속할 때 플레이어 것으로 바꿔 보낸다). 8칸 고리에 그 플레이어가 넣은 감정표현
 * ({@link EmoteSlots}) 실루엣, 빈 칸은 점선 원. 칸을 누르면 메뉴를 닫고 Kokonut_Model 플레이어 모델 애니메이션을
 * 재생한다 ({@link EmotePlayer}). 빈 칸이나 가운데 "편집" 은 슬롯 편집 화면({@link EmoteEditMenu})을 연다.
 * <p>
 * 마우스를 올린 칸이 밝아지고 가운데에 큰 실루엣과 이름이 나온다: 칸마다 툴팁을 배경 없는 아이템 툴팁
 * (tooltip_style {@value #TOOLTIP_STYLE}, 투명 스프라이트)으로 띄우고, 그 이름에 든 글리프 셋(칸 강조
 * emote/hover/&lt;칸&gt;, 작은 실루엣 emote/hicon/&lt;id&gt;, 큰 실루엣+이름 emote/big/&lt;id&gt;)을 텍스트 셰이더
 * (stretch_quads.glsl kind 4)가 마우스 옆에서 휠 자리로 옮긴다. 글리프마다 그림자 색에 캔버스 안 위치를 싣는다.
 * <p>
 * 그림·목록은 tools/emote_art.py (휠 200 x 200, 칸 가운데는 반지름 78).
 */
public final class EmoteMenu {
    static final String ID = "kokonut-emote";
    /** G 키 휠(데이터팩 다이로그)의 클릭 키: coreui:emote/&lt;칸 번호&gt;, coreui:emote/edit. */
    public static final String QUICK_PREFIX = "emote/";
    static final String EDIT = "edit";
    static final int SIZE = 200, CENTER = SIZE / 2, RADIUS = 78, SLOTS = EmoteSlots.SLOTS, HIT = 40;
    /** MenuRenderer 캔버스 폭(480) 안에서 휠이 놓이는 x (가운데 정렬). */
    static final int CANVAS_LEFT = (480 - SIZE) / 2;
    static final int CANVAS_ROWS = (SIZE + 8) / 9;
    static final String TOOLTIP_STYLE = HoverFrame.TOOLTIP_STYLE;
    static final TextColor DIM = Skin.DIM, ACCENT = Skin.ACCENT;
    /** 큰 실루엣 카드 (emote/big) 크기. */
    static final int BIG_W = 100, BIG_H = 96, ICON = 36, DISC = 112;

    private EmoteMenu() {
    }

    /** 그림을 아직 못 불러왔으면 false. */
    public static boolean open(CoreUi coreUi, Player player) {
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        if (!ready(g)) return false;
        player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.4f, 1.6f);
        coreUi.open(player, build(coreUi, g, EmoteSlots.get(player.getUniqueId())));
        return true;
    }

    static boolean ready(Map<String, Glyph> g) {
        for (String id : new String[]{"emote/ui/wheel", "emote/ui/empty", "emote/ui/ring", "emote/ui/tile",
                "emote/ui/tile_on", "emote/hover/disc", "emote/hicon/_empty", "emote/big/_empty"}) {
            if (!g.containsKey(id)) return false;
        }
        for (int i = 0; i < SLOTS; i++) if (!g.containsKey("emote/hover/" + i)) return false;
        return true;
    }

    /** 칸 i 의 가운데 (휠 기준). */
    static int slotX(int i) {
        return CENTER + (int) Math.round(Math.cos(Math.toRadians(-90 + 45 * i)) * RADIUS);
    }

    static int slotY(int i) {
        return CENTER + (int) Math.round(Math.sin(Math.toRadians(-90 + 45 * i)) * RADIUS);
    }

    /** 칸에 넣은 감정표현 (없거나, 목록에서 빠졌거나, 그림이 없으면 null). */
    static EmoteCatalog.@Nullable Emote emote(Map<String, Glyph> g, String[] slots, int i) {
        EmoteCatalog.Emote e = EmoteCatalog.get(slots[i]);
        return e != null && g.containsKey("emote/icon/" + e.glyphPath()) ? e : null;
    }

    static CoreMenu build(CoreUi coreUi, Map<String, Glyph> g, String[] slots) {
        CoreMenuBuilder b = CoreMenu.builder(ID).title(Component.text("감정표현")).theme(ThemeColour.DARK).noBackground()
                .size(SIZE, SIZE);
        b.glyph("wheel", g.get("emote/ui/wheel")).position(0, 0).add();
        for (int i = 0; i < SLOTS; i++) {
            int cx = slotX(i), cy = slotY(i);
            EmoteCatalog.Emote emote = emote(g, slots, i);
            Glyph icon = g.get(emote == null ? "emote/ui/empty" : "emote/icon/" + emote.glyphPath());
            b.glyph("slot" + i, icon).position(cx - icon.width() / 2, cy - icon.height() / 2).add();
            int slot = i;
            Component hover = Component.empty()
                    .append(hoverGlyph(g.get("emote/hover/" + i), CANVAS_LEFT, 0, CANVAS_ROWS))
                    .append(hoverGlyph(g.get(emote == null ? "emote/hicon/_empty" : "emote/hicon/" + emote.glyphPath()),
                            CANVAS_LEFT + cx - ICON / 2, cy - ICON / 2, CANVAS_ROWS))
                    .append(hoverGlyph(g.get(emote == null ? "emote/big/_empty" : "emote/big/" + emote.glyphPath()),
                            CANVAS_LEFT + CENTER - BIG_W / 2, CENTER - BIG_H / 2 - 2, CANVAS_ROWS));
            b.hotspot("hit" + i).position(cx - HIT / 2, cy - HIT / 2).size(HIT, HIT)
                    .onClick(p -> click(coreUi, p, slot))
                    .hover(hoverSource(hover)).add();
        }
        centered(b, "감정표현", CENTER - 14, Skin.INK);
        centered(b, "칸을 눌러 재생", CENTER - 2, DIM);
        Component edit = Component.text("[ 편집 ]", ACCENT);
        int w = TextWidths.width(edit);
        b.label("edit_label", edit).position(CENTER - w / 2, CENTER + 14).size(Math.max(1, w), 9).add();
        b.hotspot(EDIT).position(CENTER - w / 2 - 4, CENTER + 11).size(w + 8, 15)
                .onClick(p -> EmoteEditMenu.open(coreUi, p, 0))
                .hover(Component.text("감정표현 칸 바꾸기")).add();
        return b.build();
    }

    /**
     * 툴팁 이름에 넣는 글리프 하나: 캔버스 (x, y) 에 그려진다 (render/HoverFrame#glyph).
     * x 는 MenuRenderer 캔버스(480) 기준, y 는 메뉴 맨 위 기준.
     */
    static Component hoverGlyph(Glyph glyph, int x, int y, int rows) {
        return HoverFrame.glyph(glyph.component(0).decoration(TextDecoration.ITALIC, false), x, y, rows);
    }

    /** 글리프 툴팁 (배경 없음). MenuRenderer 는 이 툴팁에 공통 테두리 강조를 붙이지 않는다. */
    static HoverFrame.GlyphHover hoverSource(Component name) {
        return new HoverFrame.GlyphHover(name);
    }

    private static void centered(CoreMenuBuilder b, String value, int y, TextColor color) {
        Component text = Component.text(value, color);
        int width = TextWidths.width(text);
        b.label("txt" + y, text).position(CENTER - width / 2, y).size(Math.max(1, width), 9).add();
    }

    /** G 키 휠의 클릭 (coreui:emote/&lt;칸&gt; 또는 coreui:emote/edit): 세션 없이 처리한다. */
    public static void quickClick(CoreUi coreUi, Player player, Key key) {
        String rest = key.value().substring(QUICK_PREFIX.length());
        if (rest.equals(EDIT)) {
            EmoteEditMenu.open(coreUi, player, 0);
            return;
        }
        try {
            int slot = Integer.parseInt(rest);
            if (slot >= 0 && slot < SLOTS) click(coreUi, player, slot);
        } catch (NumberFormatException ignored) {
            // not ours
        }
    }

    static void click(CoreUi coreUi, Player p, int slot) {
        EmoteCatalog.Emote emote = EmoteCatalog.get(EmoteSlots.get(p.getUniqueId())[slot]);
        if (emote == null) {
            EmoteEditMenu.open(coreUi, p, slot);
            return;
        }
        coreUi.close(p);
        if (!EmoteCatalog.usable(p, emote)) {
            Messages.send(p, "아직 가지고 있지 않은 감정표현입니다.");
            return;
        }
        if (!coreUi.getServer().getPluginManager().isPluginEnabled(EmotePlayer.PLUGIN)) {
            Messages.send(p, "감정표현을 재생할 수 없습니다 (Kokonut_Model 꺼짐).");
            return;
        }
        String problem = EmotePlayer.play(coreUi, p, emote);
        if (problem != null) Messages.send(p, problem);
    }
}
