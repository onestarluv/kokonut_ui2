package org.crebs.coreui.menu.village;

import kr.gomsv.kokonutCore.api.village.VillageEffects;
import kr.gomsv.kokonutCore.api.village.VillageFundService;
import kr.gomsv.kokonutCore.api.village.VillageInfo;
import kr.gomsv.kokonutCore.api.village.VillageInvite;
import kr.gomsv.kokonutCore.api.village.VillageLevels;
import kr.gomsv.kokonutCore.api.village.VillageRole;
import kr.gomsv.kokonutCore.api.village.VillageRules;
import kr.gomsv.kokonutCore.api.village.VillageService;
import kr.gomsv.kokonutCore.api.village.VillageTech;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.crebs.coreui.menu.village.VillageMenu.Backend;
import org.crebs.coreui.menu.village.VillageMenu.Reply;
import org.crebs.coreui.menu.village.VillageStore.Donation;
import org.crebs.coreui.menu.village.VillageStore.Fund;
import org.crebs.coreui.menu.village.VillageStore.Invite;
import org.crebs.coreui.menu.village.VillageStore.Member;
import org.crebs.coreui.menu.village.VillageStore.Overview;
import org.crebs.coreui.menu.village.VillageStore.Role;
import org.crebs.coreui.menu.village.VillageStore.Tech;
import org.crebs.coreui.menu.village.VillageStore.Village;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Kokonut-Core's {@link VillageService} as the screens' {@link Backend}. The only village class that names Core types:
 * load it only after confirming Kokonut-Core is enabled, and treat a {@link LinkageError} as "Core too old".
 */
final class VillageBridge implements Backend {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ZoneId.systemDefault());
    private static final java.text.DecimalFormat NUMBER = new java.text.DecimalFormat("0.#");
    private final Server server;
    private final VillageService service;
    private final VillageFundService funds;

    private VillageBridge(Server server, VillageService service, VillageFundService funds) {
        this.server = server;
        this.service = service;
        this.funds = funds;
    }

    /** Null when Core has no village service registered. */
    static Backend find(Server server) {
        VillageService service = server.getServicesManager().load(VillageService.class);
        return service == null ? null : new VillageBridge(server, service, server.getServicesManager().load(VillageFundService.class));
    }

    @Override
    public void load(Player p, Consumer<Overview> done) {
        service.overview(p, o -> {
            if (o.failed()) { done.accept(null); return; }
            VillageInfo v = o.village();
            Consumer<Fund> show = fund -> done.accept(new Overview(v == null ? null : village(v),
                    o.invites().stream().map(VillageBridge::invite).toList(), service.createCost(), service.maxMembers(1), fund));
            if (v == null || funds == null) { show.accept(null); return; }
            VillageRole role = v.members().stream().filter(m -> m.id().equals(p.getUniqueId())).map(m -> m.role()).findFirst().orElse(VillageRole.MEMBER);
            funds.fund(p, f -> show.accept(f == null ? null : fund(f, role)));
        });
    }

    private static Fund fund(VillageFundService.Fund f, VillageRole role) {
        long cap = VillageLevels.purchaseCap(VillageLevels.level(f.experience()));
        return new Fund(f.balance(), f.exchangeable(), f.purchased(), cap == VillageLevels.UNLIMITED ? -1 : cap, f.points(), f.pointPrice(),
                VillageRules.MIN_DONATION, VillageRules.buysPoints(role), VillageRules.invests(role),
                Arrays.stream(VillageTech.values()).map(t -> tech(t, f.level(t))).toList(),
                f.donations().stream().map(d -> new Donation(d.name(), d.amount(), day(d.at()))).toList());
    }

    static Tech tech(VillageTech tech, int level) {
        return new Tech(tech.code(), tech.label(), level, tech.maxLevel(), tech.cost(), tech.open(), effect(tech),
                level == 0 ? "" : value(tech, level), level >= tech.maxLevel() ? "" : value(tech, level + 1));
    }

    private static String effect(VillageTech tech) {
        return switch (tech) {
            case TRADE -> "하루 첫 출항 보상";
            case ATTACK -> "직접 공격 피해";
            case HEALTH -> "최대 체력";
            case WORKSHOP -> "설비 가공 시간";
            case BLESSING -> "숙련도 경험치";
            case ARTISAN -> "장인의 기운 충전량";
            case LABORATORY -> "각인 장비 지정";
            case FEAST -> "";
        };
    }

    private static String value(VillageTech tech, int level) {
        return switch (tech) {
            case TRADE -> "+" + VillageEffects.tradeGold(level) + "골드";
            case ATTACK -> "+" + NUMBER.format(VillageEffects.attackDamage(level));
            case HEALTH -> "+" + NUMBER.format(VillageEffects.maxHealth(level));
            case WORKSHOP -> "-" + (100 - VillageEffects.makeMillis(100, level)) + "%";
            case BLESSING -> "+" + VillageEffects.skillPercent(level) + "%";
            case ARTISAN -> "+" + Math.round(VillageEffects.gaugeMultiplier(level) * 100 - 100) + "%";
            case LABORATORY -> "하루 " + VillageEffects.gearDesignations(level) + "회";
            case FEAST -> "";
        };
    }

    private Village village(VillageInfo v) {
        var members = v.members().stream().map(m -> new Member(m.id(), m.nickname(), m.name(), role(m.role()),
                day(m.joinedAt()), lastSeen(m.id(), m.lastSeen()), m.intro())).toList();
        String home = v.home() == null ? "-" : v.home().describe();
        return new Village(v.id(), v.name(), v.level(), v.experience(), VillageLevels.start(v.level()), VillageLevels.next(v.level()), members, v.maxMembers(), v.chunks(), VillageRules.maxChunks(members.size()),
                service.chunkCost((int) v.chunks() + 1, members.size()), home, day(v.createdAt()), v.icon(),
                v.notice(), v.noticeBy() == null ? "" : v.noticeBy(), day(v.noticeAt()));
    }

    private static Invite invite(VillageInvite i) {
        return new Invite(i.villageId(), i.villageName(), i.icon(), i.level(), i.members(), i.maxMembers(), i.inviterName(), day(i.invitedAt()));
    }

    private static Role role(VillageRole role) {
        return Role.valueOf(role.name());
    }

    private static String day(Instant at) {
        return at == null ? "-" : DAY.format(at);
    }

    /** "접속 중" when online on this server; otherwise how long ago the member was last seen. */
    private String lastSeen(UUID id, Instant at) {
        if (server.getPlayer(id) != null) return "접속 중";
        if (at == null) return "-";
        Duration ago = Duration.between(at, Instant.now());
        if (ago.toMinutes() < 5) return "방금 전";
        if (ago.toHours() < 1) return ago.toMinutes() + "분 전";
        if (ago.toDays() < 1) return ago.toHours() + "시간 전";
        if (ago.toDays() < 2) return "어제";
        if (ago.toDays() < 30) return ago.toDays() + "일 전";
        return day(at);
    }

    private static Consumer<VillageService.Result> reply(Consumer<Reply> done) {
        return r -> done.accept(new Reply(r.success(), r.message()));
    }

    @Override public void create(Player p, String name, Consumer<Reply> done) { service.create(p, name, reply(done)); }
    @Override public void invite(Player p, String target, Consumer<Reply> done) { service.invite(p, target, reply(done)); }
    @Override public void accept(Player p, long village, Consumer<Reply> done) { service.accept(p, village, reply(done)); }
    @Override public void decline(Player p, long village, Consumer<Reply> done) { service.decline(p, village, reply(done)); }
    @Override public void leave(Player p, Consumer<Reply> done) { service.leave(p, reply(done)); }
    @Override public void kick(Player p, UUID target, Consumer<Reply> done) { service.kick(p, target, reply(done)); }
    @Override public void setRole(Player p, UUID target, Role role, Consumer<Reply> done) {
        service.setRole(p, target, VillageRole.valueOf(role.name()), reply(done));
    }
    @Override public void setIcon(Player p, String icon, Consumer<Reply> done) { service.setIcon(p, icon, reply(done)); }
    @Override public void setNotice(Player p, String text, Consumer<Reply> done) { service.setNotice(p, text, reply(done)); }
    @Override public void setIntro(Player p, String text, Consumer<Reply> done) { service.setIntro(p, text, reply(done)); }
    @Override public void home(Player p, Consumer<Reply> done) { service.teleportHome(p, reply(done)); }
    @Override public void claimChunk(Player p, Consumer<Reply> done) { service.claimChunk(p, reply(done)); }
    @Override public void unclaimChunk(Player p, Consumer<Reply> done) { service.unclaimChunk(p, reply(done)); }
    @Override public void setHome(Player p, Consumer<Reply> done) { service.setHome(p, reply(done)); }
    @Override public void transfer(Player p, UUID target, Consumer<Reply> done) { service.transfer(p, target, reply(done)); }
    @Override public void disband(Player p, Consumer<Reply> done) { service.disband(p, reply(done)); }
    @Override public void donate(Player p, UUID request, long amount, Consumer<Reply> done) { funds.donate(p, request, amount, reply(done)); }
    @Override public void buyPoints(Player p, UUID request, int count, long price, Consumer<Reply> done) { funds.buyPoints(p, request, count, price, reply(done)); }
    @Override public void invest(Player p, Tech tech, Consumer<Reply> done) { funds.invest(p, VillageTech.of(tech.code()).orElseThrow(), tech.level(), reply(done)); }
    @Override public boolean toggleTerritoryView(Player p) { return service.toggleTerritoryView(p); }
}
