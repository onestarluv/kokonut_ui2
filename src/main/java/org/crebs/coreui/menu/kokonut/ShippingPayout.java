package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.currency.CurrencyChangeContext;
import kr.gomsv.kokonutCore.api.util.CurrencyUtil;
import org.crebs.coreui.menu.shipping.ShippingBins;
import org.crebs.coreui.menu.shipping.ShippingTotals;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;

/** Pays shipping bin sales through Kokonut-Core's currency API (worker thread). Only loaded while Core is enabled. */
public final class ShippingPayout implements ShippingBins.Payout {
    @Override
    public void pay(java.util.UUID owner, ShippingTotals totals, String reason) {
        var context = new CurrencyChangeContext("shipping_bin", reason, owner);
        double silver = totals.of(Currency.SILVER);
        long gold = (long) totals.of(Currency.GOLD), kokonut = (long) totals.of(Currency.KOKONUT);
        if (silver > 0) CurrencyUtil.addSilver(owner, silver, context);
        if (gold > 0) CurrencyUtil.addGold(owner, gold, context);
        if (kokonut > 0) CurrencyUtil.addKokonut(owner, kokonut, context);
        QuestHooks.progress(owner, "ship", 1);
    }
}
