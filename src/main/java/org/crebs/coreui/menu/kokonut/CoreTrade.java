package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.trade.TradeService;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.menu.trade.TradeBoard;
import org.crebs.coreui.menu.trade.TradeMenu;
import org.crebs.coreui.menu.trade.TradeMenu.Page;

import java.util.function.Consumer;

/**
 * Connects the trade screens to {@link TradeService} (Kokonut-Contents). Every press goes to the service, which checks
 * it against the database, and the screen is drawn again from its answer.
 * Only load this class after confirming Kokonut-Core is enabled.
 */
public final class CoreTrade {
    private CoreTrade() {
    }

    public static void open(CoreUi coreUi, Player player, Page page) {
        TradeService trade = coreUi.getServer().getServicesManager().load(TradeService.class);
        if (trade == null) Messages.send(player, "지금은 무역을 할 수 없습니다.");
        else trade.board(player, answer -> {
            if (answer.board() == null || answer.refused() != null) Messages.send(player, answer.refused());
            else show(coreUi, trade, player, answer.board(), page);
        });
    }

    private static void show(CoreUi coreUi, TradeService trade, Player player, TradeService.Board board, Page page) {
        if (!player.isOnline()) return;
        TradeMenu.show(coreUi, player, board(board), page, new TradeMenu.Actions() {
            public void page(Player p, Page next) {
                show(coreUi, trade, p, board, next);
            }

            public void claim(Player p, int ship) {
                trade.claim(p, ship, answered(p, Page.LIST));
            }

            public void reroll(Player p) {
                trade.reroll(p, answered(p, Page.REROLL));
            }

            public void upgrade(Player p, TradeBoard.Upgrade upgrade) {
                trade.upgrade(p, TradeService.Upgrade.valueOf(upgrade.name()), answered(p, page));
            }

            public void close(Player p) {
                coreUi.close(p);
            }

            private Consumer<TradeService.Answer> answered(Player p, Page next) {
                return answer -> {
                    if (answer.refused() != null) Messages.send(p, answer.refused());
                    else p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.NEUTRAL, .5f, 1f);
                    if (answer.board() == null) coreUi.close(p);
                    else show(coreUi, trade, p, answer.board(), next);
                };
            }
        });
    }

    static TradeBoard board(TradeService.Board board) {
        return new TradeBoard(board.ships().stream().map(ship -> new TradeBoard.Ship(ship.number(), TradeBoard.State.valueOf(ship.state().name()),
                ship.goods().stream().map(good -> TradeBoard.goods(good.item(), good.name(), good.amount(), good.placed())).toList(),
                ship.left(), ship.total(), ship.gold())).toList(), board.rerollLeft(), board.slots(), board.speed(), board.amount());
    }
}
