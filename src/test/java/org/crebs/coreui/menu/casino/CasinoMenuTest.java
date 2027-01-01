package org.crebs.coreui.menu.casino;

import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.Backdrop;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.casino.CasinoView.*;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.style.Skin;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** 카지노 화면을 가장 꽉 찬 상태로 그려 본다. */
class CasinoMenuTest {
    /** 저장소에 없는 카드 그림의 크기 (local-assets.txt): 그림 없이도 배치를 검사한다. */
    private static final Map<String, String[]> LOCAL = new HashMap<>();
    static {
        try {
            for (String line : Files.readAllLines(Path.of("local-assets.txt"))) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] part = line.split(" ");
                LOCAL.put(part[0].replaceFirst("^bundled-glyphs/", "").replaceFirst("\\.png$", ""), part[1].split("x"));
            }
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) {
            Path file = Path.of("src/main/resources/bundled-glyphs/" + key + ".png");
            int w = 16, h = 16;
            if (key.toString().startsWith("casino/")) try {
                String[] size = LOCAL.get(key.toString());
                if (size != null) {
                    w = Integer.parseInt(size[0]);
                    h = Integer.parseInt(size[1]);
                } else {
                    assertTrue(Files.exists(file), file.toString());
                    var image = ImageIO.read(file.toFile());
                    w = image.getWidth();
                    h = image.getHeight();
                }
            } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            return new Glyph((String) key, w, h, 8, h, Glyph.ALL_OFFSETS);
        }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final String NAME = "가나다라마바사아";

    private static Seat seat(String chips, String state, int cards) {
        return new Seat(UUID.randomUUID(), NAME, chips, state, true, Look.TURN, Collections.nCopies(cards, "back"));
    }

    private static Button b(String label) { return new Button(label, true, p -> { }); }

    private static final Stepper STEPPER = new Stepper("레이즈", "19,900", p -> { }, p -> { }, List.of(b("최소"), b("팟 1/2"), b("팟"), b("올인")));

    private static final Fx FX = new Fx("블랙잭!", Tone.GOOD, 9, List.of(new Flight(0, CasinoView.TABLE, 0), new Flight(1, CasinoView.TABLE, 60), new Flight(CasinoView.TABLE, CasinoView.ME, 100)),
            List.of("h0", "hk"));

    static Map<String, CasinoView> full() {
        List<Button> four = List.of(b("일어나기"), b("폴드"), b("올인 12,000"), b("레이즈 12,000"));
        Map<String, CasinoView> all = new LinkedHashMap<>();
        all.put("holdem", new Holdem("칩 100,000,000", Collections.nCopies(3, seat("20,000", "레이즈 12,000", 2)), "20,000", List.of("h0", "s7", "dk", "c0", "empty"),
                "스트레이트 플러시", List.of("hk", "sa"), "스트레이트 플러시", "레이즈 12,000", true, FX, 1, STEPPER, four));
        for (int cards : new int[]{2, 5, 9}) all.put("blackjack" + cards, new Blackjack("칩 100,000,000", Collections.nCopies(cards, "cq"), "10", "", Collections.nCopies(2, seat("18 / 21", "버스트 -1,000", cards)),
                List.of(new Hand(Collections.nCopies(cards, "s2"), "21", "버스트 -2,000", true, 3), new Hand(Collections.nCopies(cards, "s2"), "21", "블랙잭 +1,500", false, -3)), FX, .5, null, four));
        all.put("blackjack-one", new Blackjack("칩 100,000,000", Collections.nCopies(6, "cq"), "26", "", List.of(), List.of(new Hand(Collections.nCopies(9, "s2"), "21", "버스트 -2,000", true, 3)), FX, .5, null, four));
        all.put("blackjack-bet", new Blackjack("칩 100,000,000", List.of(), "", "다음 판부터 참가", List.of(), List.of(), FX, .5, STEPPER, four));
        for (int cards : new int[]{0, 1, 14}) all.put("oldmaid" + cards, new OldMaid("칩 100,000,000", Collections.nCopies(3, seat("", cards + "장", cards)),
                new Backs(NAME + "의 카드 고르기", cards, (p, i) -> { }, 0, 10, NAME + " ← " + NAME + " · 10 두 장 버림"), "판돈 200,000", Collections.nCopies(cards, "joker"), cards - 1, 100, 1, cards == 0 ? STEPPER : null, four));
        all.put("oldmaid-reveal", new OldMaid("칩 100,000,000", List.of(), new Reveal(NAME, "← " + NAME, List.of(new Sprite("joker", -24, 0), new Sprite("back_half", 24, 0), new Sprite("edge", 0, 0),
                new Sprite("spark", 56, -24), new Sprite("spark_small", -56, 24)), "도둑을 넘김!", Tone.BAD), "+200,000", List.of(), -1, 100, -1, null, four));
        all.put("oldmaid-note", new OldMaid("칩 100,000,000", List.of(), new Note("다른 사람을 기다리는 중"), "+200,000", List.of(), -1, 100, -1, null, four));
        all.put("counter", new Counter("100,000,000", "9,999,999,999", "100,000,000", "100,000,000", "90,000,000", "10,000,000",
                new Stepper("금액", "100,000,000", p -> { }, p -> { }, List.of(b("1만"), b("5만"), b("10만"), b("칩 전부"))), b("칩 사기"), b("실버로 바꾸기")));
        return all;
    }

    @Test
    void everythingStaysOnTheScreen() throws Exception {
        for (var e : full().entrySet()) {
            CoreMenu menu = CasinoMenu.build(GLYPHS, e.getValue(), p -> { });
            Backdrop.assertSolid(menu);
            for (var element : menu.getElements()) {
                boolean drawn = element instanceof LabelElement || element instanceof GlyphElement glyph && glyph.glyph().id().startsWith("casino/");
                if (!drawn) continue;
                var at = element.bounds();
                assertTrue(at.x() >= Skin.MARGIN + 12 && at.x() + at.width() <= Skin.MARGIN + 443, e.getKey() + " " + element.id() + " " + at);
                assertFalse(at.y() < 256 && at.y() + at.height() > 256, e.getKey() + " 이음매 " + element.id() + " " + at);
                if (element instanceof LabelElement) assertNotEquals(8, at.y() % 9, e.getKey() + " " + element.id());
            }
        }
    }

    @Test
    void eachFaceDownCardIsItsOwnButton() {
        List<Integer> picked = new ArrayList<>();
        CoreMenu menu = CasinoMenu.build(GLYPHS, new OldMaid("칩 100,000,000", List.of(), new Backs("", 14, (p, i) -> picked.add(i), -1, 0, ""), "", List.of(), -1, 100, 1, null, List.of()), p -> { });
        List<HotspotElement> cards = menu.getElements().stream().filter(HotspotElement.class::isInstance).map(HotspotElement.class::cast).filter(e -> e.bounds().y() == 98).toList();
        cards.forEach(card -> card.onClick().accept(null));
        assertEquals(java.util.stream.IntStream.range(0, 14).boxed().toList(), picked);
        for (int i = 1; i < cards.size(); i++) assertTrue(cards.get(i).bounds().x() >= cards.get(i - 1).bounds().x() + cards.get(i - 1).bounds().width());
    }
}
