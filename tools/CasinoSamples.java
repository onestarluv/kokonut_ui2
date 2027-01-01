import org.crebs.coreui.menu.casino.CasinoView;
import org.crebs.coreui.menu.casino.CasinoView.*;

import java.util.*;

/** 카지노 화면 미리보기에 쓰는 예시 값. */
final class CasinoSamples {
    static Button b(String label) { return new Button(label, false, p -> { }); }
    static Button main(String label) { return new Button(label, true, p -> { }); }
    static Seat seat(String name, String chips, String state, Look look, String... cards) {
        return new Seat(UUID.randomUUID(), name, chips, state, state.startsWith("+") || state.endsWith("등"), look, List.of(cards));
    }
    static String[] backs(int n) { return Collections.nCopies(n, "back").toArray(String[]::new); }
    static List<Button> row(Button... four) { return Arrays.asList(four); }

    static Map<String, CasinoView> all() {
        Map<String, CasinoView> out = new LinkedHashMap<>();
        out.put("holdem", new Holdem("칩 464", List.of(seat("멋토", "522", "레이즈 12", Look.NORMAL, backs(2)), seat("쏠", "308", "폴드", Look.OUT),
                seat("노밥", "658", "콜 12", Look.NORMAL, backs(2))), "48", List.of("h0", "s7", "dk", "c0", "empty"), "턴", List.of("hk", "sa"), "투 페어", "", false, Fx.NONE, .66,
                new Stepper("레이즈", "36", p -> { }, p -> { }, List.of(b("최소"), b("팟 1/2"), b("팟"), b("올인"))), row(null, b("폴드"), b("콜 12"), main("레이즈 36"))));
        out.put("holdem-result", new Holdem("칩 536", List.of(seat("멋토", "486", "원 페어", Look.NORMAL, "da", "s9"), seat("쏠", "308", "폴드", Look.OUT),
                seat("노밥", "622", "원 페어", Look.NORMAL, "cj", "h8")), "120", List.of("h0", "s7", "dk", "c0", "d4"), "투 페어", List.of("hk", "sa"), "투 페어", "+120", true, new Fx("승리!", Tone.GOOD, 5, List.of(new Flight(CasinoView.TABLE, CasinoView.ME, 70)), List.of("h0", "dk", "c0", "hk", "sa")), .5,
                null, row(b("일어나기"), null, null, null)));
        out.put("holdem-wait", new Holdem("칩 500", List.of(), null, List.of(), "다른 사람을 기다리는 중", List.of(), "", "", false, Fx.NONE, -1, null, row(b("일어나기"), null, null, null)));
        out.put("blackjack", new Blackjack("칩 464", List.of("cq", "back"), "10", "", List.of(seat("쏠", "18", "베팅 20", Look.NORMAL, "d9", "s9"), seat("디와즈", "13", "베팅 10", Look.NORMAL, "h3", "c0")),
                List.of(new Hand(List.of("s5", "h6"), "11", "베팅 10", true, 0)), Fx.NONE, .8, null, row(main("히트"), b("스탠드"), b("더블 20"), new Button("스플릿", false, null))));
        out.put("blackjack-bet", new Blackjack("칩 464", List.of(), "", "칩을 거세요", List.of(seat("쏠", "", "베팅 20", Look.NORMAL), seat("디와즈", "", "", Look.NORMAL)), List.of(), Fx.NONE, .6,
                new Stepper("베팅", "30", p -> { }, p -> { }, List.of(b("최소"), b("절반"), b("두 배"), b("최대"))), row(b("일어나기"), null, null, main("베팅 30"))));
        out.put("blackjack-split", new Blackjack("칩 424", List.of("cq", "d3", "s8"), "21", "", List.of(seat("쏠", "24", "버스트 -20", Look.NORMAL, "d9", "s5", "h0"), seat("디와즈", "21 / 17", "-10", Look.NORMAL, "h8", "c3", "d0", "s8", "h9")),
                List.of(new Hand(List.of("s8", "h3", "dk"), "21", "무승부", true, 0), new Hand(List.of("c8", "h2", "d4", "s5"), "19", "패 -10", true, 0)), new Fx("패배", Tone.PLAIN, 0, List.of(), List.of()), .5, null, row(b("일어나기"), main("건너뛰기 1/3"), null, null)));
        out.put("holdem-flop", new Holdem("칩 464", List.of(seat("멋토", "522", "콜 12", Look.TURN, backs(2)), seat("노밥", "658", "", Look.NORMAL, backs(2))),
                "36", List.of("h0", "s7", "back_half", "empty", "empty"), "프리플랍", List.of("hk", "sa"), "하이 카드", "", false, new Fx("", Tone.PLAIN, 0, List.of(new Flight(0, CasinoView.TABLE, 60)), List.of()),
                -1, null, row(null, null, null, null)));
        out.put("blackjack-deal", new Blackjack("칩 454", List.of("cq"), "10", "", List.of(seat("쏠", "9", "베팅 20", Look.NORMAL, "d9", "back")),
                List.of(new Hand(List.of("s5", "edge"), "5", "베팅 10", false, 0)), Fx.NONE, -1, null, row(null, null, null, null)));
        out.put("blackjack-win", new Blackjack("칩 489", List.of("cq", "d6", "s8"), "24", "딜러 버스트", List.of(seat("쏠", "18", "승 +20", Look.NORMAL, "d9", "s9")),
                List.of(new Hand(List.of("sa", "hk"), "21", "블랙잭 +15", true, 0)), new Fx("블랙잭!", Tone.GOOD, 5, List.of(new Flight(CasinoView.TABLE, CasinoView.ME, 50), new Flight(CasinoView.TABLE, 0, 50)), List.of()),
                -1, null, row(b("일어나기"), null, null, null)));
        out.put("oldmaid", new OldMaid("칩 4,800", List.of(seat("멋토", "", "5장", Look.NORMAL, backs(5)), seat("쏠", "", "1등", Look.OUT), seat("노밥", "", "7장", Look.NORMAL, backs(7))),
                new Backs("노밥의 카드 고르기", 7, (p, i) -> { }, -1, 0, "멋토 ← 핑퐁 · 8 두 장 버림"), "판돈 300", List.of("s4", "hj", "c8", "joker", "da"), 4, 100, .5, null, row(null, null, null, b("카드 섞기"))));
        out.put("oldmaid-ready", new OldMaid("칩 4,800", List.of(seat("멋토", "", "준비", Look.NORMAL), seat("노밥", "", "", Look.NORMAL)), new Note("판돈 100"), "", List.of(), -1, 100, .7,
                new Stepper("판돈", "100", p -> { }, p -> { }, List.of(b("없음"), b("절반"), b("두 배"), b("최대"))), row(b("일어나기"), null, null, main("100 걸고 준비"))));
        out.put("oldmaid-end", new OldMaid("칩 4,800", List.of(seat("멋토", "", "3등", Look.OUT), seat("쏠", "", "1등", Look.OUT), seat("노밥", "", "4등", Look.OUT)),
                new Reveal("도둑", "노밥", List.of(new Sprite("joker", 0, 0)), "2등", Tone.BAD), "판돈 300", List.of(), -1, 100, -1, null, 
                row(b("일어나기"), null, null, main("시작"))));
        var two = List.of(seat("멋토", "", "5장", Look.NORMAL, backs(5)), seat("노밥", "", "6장", Look.TURN, backs(6)));
        var hand = List.of("s4", "hj", "c8", "da");
        out.put("oldmaid-shuffle", new OldMaid("칩 4,800", two, new Reveal("", "", List.of(new Sprite("back", -52, 3), new Sprite("back", 52, -3), new Sprite("back", -34, -1), new Sprite("back", 34, 1),
                new Sprite("back", -16, 2), new Sprite("back", 16, -2)), "", Tone.PLAIN), "판돈 300", List.of(), -1, 100, -1, null, row(null, null, null, null)));
        out.put("oldmaid-lift", new OldMaid("칩 4,800", two, new Backs("", 7, null, 3, 10, "핑퐁 ← 노밥"), "판돈 300", hand, -1, 100, -1, null, row(null, null, null, null)));
        out.put("oldmaid-pair", new OldMaid("칩 4,800", two, new Reveal("핑퐁", "← 노밥", List.of(new Sprite("c8", -21, 0), new Sprite("d8", 21, 0), new Sprite("spark", -52, -18),
                new Sprite("spark_small", 50, -24), new Sprite("spark", 53, 14), new Sprite("spark_small", -50, 20)), "짝!", Tone.GOOD), "판돈 300", List.of("s4", "hj", "da"), -1, 100, -1, null, row(null, null, null, null)));
        out.put("oldmaid-joker", new OldMaid("칩 4,800", two, new Reveal("핑퐁", "← 노밥", List.of(new Sprite("joker", 2, 0)), "도둑!", Tone.BAD), "판돈 300", List.of("s4", "hj", "c8", "da", "joker"), 4, 100, -1, null, row(null, null, null, null)));
        out.put("counter", new Counter("6,240", "1,284,000", "5,000", "50,000", "45,000", "5,000",
                new Stepper("금액", "5,000", p -> { }, p -> { }, List.of(b("1천"), b("5천"), b("1만"), b("칩 전부"))), main("칩 사기"), main("실버로 바꾸기")));
        return out;
    }
}
