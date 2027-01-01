package org.crebs.coreui.menu.casino;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 카지노 화면 한 장에 그릴 것. 규칙·칩·차례는 Kokonut_Casino 가 정하고 여기에는 보이는 값만 담는다. 카드 이름은 그림 이름
 * ({@code casino/<이름>_l}): {@code sa}, {@code h0}(하트 10), {@code joker}, 뒤집힌 카드 {@code back}, 빈칸 {@code empty}.
 */
public sealed interface CasinoView {
    /** 아래 버튼 넷의 왼쪽부터. {@code null} 은 빈 자리, {@code act} 가 null 이면 누를 수 없는 버튼. */
    List<Button> buttons();

    enum Look { NORMAL, OUT, TURN }

    record Button(String label, boolean main, Consumer<Player> act) { }

    /** 다른 사람의 자리. {@code gold} 는 {@code state} 를 금색으로 (딴 칩, 등수). */
    record Seat(UUID id, String name, String chips, String state, boolean gold, Look look, List<String> cards) { }

    /** 금액 고르기: - 값 +, 그 아래 바로가기. */
    record Stepper(String label, String value, Consumer<Player> minus, Consumer<Player> plus, List<Button> quick) { }

    /** {@code time}: 남은 시간의 비율 0~1, 내 차례가 아니면 음수. */
    record Holdem(String chips, List<Seat> others, String pot, List<String> board, String street, List<String> hand,
                  String rank, String detail, boolean gold, Fx fx, double time, Stepper stepper, List<Button> buttons) implements CasinoView { }

    /** {@code dx}: 버스트했을 때 흔들리는 만큼. */
    record Hand(List<String> cards, String value, String detail, boolean active, int dx) { }

    /**
     * 홀덤·블랙잭의 움직이는 것. {@code word} 는 테이블 오른쪽 큰 글자이고 {@code spark} 는 둘레 반짝임이 퍼진 정도(0 이면 없음),
     * {@code lit} 은 위로 올려 보일 카드 (이긴 다섯 장).
     */
    record Fx(String word, Tone tone, int spark, List<Flight> flights, List<String> lit) {
        public static final Fx NONE = new Fx("", Tone.PLAIN, 0, List.of(), List.of());
    }

    /** 날아가는 칩: {@code others} 의 번호, {@link #TABLE}(팟·딜러), {@link #ME}. {@code percent} 는 온 거리. */
    record Flight(int from, int to, int percent) { }

    int TABLE = -1, ME = -2;

    record Blackjack(String chips, List<String> dealer, String dealerValue, String note, List<Seat> others, List<Hand> hands,
                     Fx fx, double time, Stepper stepper, List<Button> buttons) implements CasinoView { }

    /** {@code raised}: 내 패에서 살짝 올려 보일 카드 (방금 뽑았거나 뽑히는 중), 없으면 -1. {@code spread}: 패를 펼친 정도 0~100 (섞는 동안 모인다). */
    record OldMaid(String chips, List<Seat> others, Felt felt, String pot, List<String> hand, int raised, int spread, double time, Stepper stepper, List<Button> buttons) implements CasinoView { }

    /** 도둑잡기 테이블 가운데. */
    sealed interface Felt { }

    record Note(String text) implements Felt { }

    /**
     * 뽑힐 사람의 뒤집힌 카드들. {@code pick}: 카드를 눌렀을 때, 내 차례가 아니면 null. {@code lifted} 번째는 {@code lift} 만큼 올라온다.
     * {@code last} 는 바로 앞 차례에 있었던 일.
     */
    record Backs(String head, int count, java.util.function.ObjIntConsumer<Player> pick, int lifted, int lift, String last) implements Felt { }

    enum Tone { PLAIN, GOOD, BAD }

    /** 뒤집는 장면: 왼쪽 두 줄, 가운데 카드들, 오른쪽 큰 글자. {@code BAD} 는 테이블이 붉어진다. */
    record Reveal(String top, String bottom, List<Sprite> sprites, String word, Tone tone) implements Felt { }

    /** 가운데에서 {@code dx}, {@code dy} 만큼 옮긴 그림. 카드 말고도 {@code back_half}, {@code edge}, {@code spark}, {@code spark_small}. */
    record Sprite(String image, int dx, int dy) { }

    /** 창구. 칩 {@code amount} 개를 실버 {@code cost} 로 사거나, 수수료 {@code fee} 를 뺀 실버 {@code toSilver} 로 바꾼다. */
    record Counter(String chips, String silver, String amount, String cost, String toSilver, String fee, Stepper stepper, Button buy, Button sell) implements CasinoView {
        @Override public List<Button> buttons() { return java.util.Arrays.asList(buy, sell); }
    }

    /** 글 속의 숫자. 없으면 0. */
    static long number(String text) {
        String digits = text.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? 0 : Long.parseLong(digits);
    }
}
