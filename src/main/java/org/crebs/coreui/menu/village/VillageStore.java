package org.crebs.coreui.menu.village;

import java.util.List;
import java.util.UUID;

/**
 * What the village screens draw, already formatted (dates, "접속 중"). {@link VillageBridge} fills it from
 * Kokonut-Core's village service; {@link #sample()} is the fixed sample village for the offline preview tool.
 * Nothing here names Core classes, so the screens load without Kokonut-Core.
 */
final class VillageStore {
    /** Kokonut-Core roles ({@code OWNER, OFFICER, MEMBER}) with the names players see. */
    enum Role {
        OWNER("마을장"), OFFICER("관리자"), MEMBER("주민");
        final String label;
        Role(String label) { this.label = label; }
        boolean manages() { return this != MEMBER; }
    }

    /**
     * {@code account} is the Minecraft name whose skin the 8 px head shows; {@code name} is the nickname shown;
     * {@code intro} is the member's own introduction (empty when not written).
     */
    record Member(UUID id, String name, String account, Role role, String joined, String lastSeen, String intro) { }

    /** Immutable snapshot the screens draw. {@code icon} is a vanilla item key, or {@code "vil"} (the hand-drawn village icon). */
    /** {@code nextChunkCost}: silver for the next chunk (0 free, -1 when the territory is full of {@code maxChunks}). */
    /** {@code levelStart}, {@code nextLevel}: accumulated XP where this level and the next one start; -1 at the last level. */
    record Village(long id, String name, int level, long experience, long levelStart, long nextLevel, List<Member> members, int maxMembers, long chunks, int maxChunks, long nextChunkCost,
                   String home, String founded, String icon, String notice, String noticeBy, String noticeAt) {
        Member owner() {
            return members.stream().filter(m -> m.role() == Role.OWNER).findFirst().orElse(null);
        }

        Member member(UUID id) {
            return members.stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
        }
    }

    /** A pending invitation shown to players without a village. */
    record Invite(long villageId, String name, String icon, int level, long members, int maxMembers, String inviter, String at) { }

    /** {@code effect}: what it changes; {@code now}, {@code next}: the value at this level and the next one, empty when there is none. */
    record Tech(String code, String name, int level, int max, int cost, boolean open, String effect, String now, String next) { }

    record Donation(String name, long amount, String at) { }

    /**
     * {@code exchangeable}: XP over the last level; {@code cap}: most points bought in total at this level, -1 without a
     * limit; {@code price}: silver for one point, 0 when buying is closed; {@code buys}, {@code invests}: what the viewer may do.
     */
    record Fund(long balance, long exchangeable, long purchased, long cap, long points, long price, long minDonation,
                boolean buys, boolean invests, List<Tech> techs, List<Donation> donations) {
        /** Most points the fund can buy now. */
        long buyable() {
            if (price <= 0) return 0;
            long afford = balance / price;
            return cap < 0 ? afford : Math.max(0, Math.min(afford, cap - purchased));
        }
    }

    /**
     * The viewer's village (null when not in one), their invitations, and the founding cost in silver. {@code fund} is null
     * without a village or when it could not be loaded.
     */
    record Overview(Village village, List<Invite> invites, long createCost, int startMembers, Fund fund) { }

    private VillageStore() {
    }

    static final UUID SAMPLE_OWNER = new UUID(0, 1);

    /** Sample data for {@code tools/MenuPreview}: a village seen by its 마을장, or no village with two invitations. */
    static Overview sample(boolean member) {
        if (!member) {
            return new Overview(null, List.of(
                    new Invite(7, "벚꽃 마을", "cherry_sapling", 3, 11, 12, "달빛", "2026.11.13"),
                    new Invite(9, "바다 마을", "nautilus_shell", 1, 3, 12, "모래", "2026.11.12")), 100_000, 12, null);
        }
        List<Member> members = List.of(
                new Member(SAMPLE_OWNER, "핑퐁", "MHF_Steve", Role.OWNER, "2026.11.08", "접속 중", "코코넛 마을을 만든 핑퐁입니다.\n광장 공사 중이니 원목 기부 환영합니다!"),
                new Member(new UUID(0, 2), "달빛", "MHF_Alex", Role.OFFICER, "2026.11.08", "1시간 전", "밤에 주로 접속합니다. 낚시 좋아합니다."),
                new Member(new UUID(0, 3), "모래", "MHF_Villager", Role.MEMBER, "2026.11.08", "어제", ""),
                new Member(new UUID(0, 9), "별빛", "MHF_Zombie", Role.MEMBER, "2026.11.08", "방금 전", ""),
                new Member(new UUID(0, 4), "솔솔", "MHF_Pig", Role.MEMBER, "2026.11.09", "접속 중", "농사 담당! 밀 필요하면 말해 주십시오."),
                new Member(new UUID(0, 6), "도토리", "MHF_Cow", Role.MEMBER, "2026.11.09", "어제", "건축 연습 중입니다."),
                new Member(new UUID(0, 7), "바람", "MHF_Sheep", Role.MEMBER, "2026.11.09", "2시간 전", ""),
                new Member(new UUID(0, 5), "하늘", "MHF_Chicken", Role.MEMBER, "2026.11.10", "3일 전", ""),
                new Member(new UUID(0, 8), "초코", "MHF_Creeper", Role.MEMBER, "2026.11.10", "접속 중", "광산 탐험가입니다."));
        Village village = new Village(1, "코코넛 마을", 3, 2_345, 1_750, 2_850, members, 12, 34, 400, 30_000, "home1 · home1 · 120, 64, -340", "2026.11.08", "vil",
                "이번 주말에 마을 광장 공사를 합니다.\n참나무 원목을 창고 상자에 넣어 주십시오!\n\n공사 중에는 광장 대신 북쪽 다리로 다녀 주십시오.",
                "핑퐁", "2026.11.09");
        return new Overview(village, List.of(), 100_000, 12, sampleFund(true));
    }

    static Fund sampleFund(boolean owner) {
        List<Tech> techs = List.of(
                new Tech("trade", "무역", 1, 2, 3, true, "하루 첫 출항 보상", "+1골드", "+2골드"),
                new Tech("attack", "공격력", 0, 4, 2, true, "직접 공격 피해", "", "+0.5"),
                new Tech("health", "체력", 4, 4, 1, true, "최대 체력", "+4", ""),
                new Tech("workshop", "공동 작업장", 1, 4, 1, true, "설비 가공 시간", "-5%", "-10%"),
                new Tech("blessing", "마을의 가호", 0, 3, 3, true, "숙련도 경험치", "", "+3%"),
                new Tech("artisan", "장인의 손길", 0, 3, 2, true, "장인의 기운 충전량", "", "+10%"),
                new Tech("feast", "마을 잔치", 0, 4, 2, false, "", "", ""),
                new Tech("laboratory", "각인 연구소", 2, 5, 1, true, "각인 장비 지정", "하루 2회", "하루 3회"));
        List<Donation> donations = List.of(new Donation("달빛", 50_000, "2026.12.28"), new Donation("핑퐁", 1_250_000, "2026.12.27"),
                new Donation("솔솔", 1_000, "2026.12.27"), new Donation("도토리", 30_000, "2026.12.25"), new Donation("열두글자까지되는긴닉네임", 1_000_000_000, "2026.12.24"));
        return new Fund(345_600, 0, 8, 10, 2, 100_000, 1_000, owner, owner, techs, donations);
    }
}
