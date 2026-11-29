package org.crebs.coreui.menu.shipping;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.jspecify.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What a set of shipped stacks pays, per currency. Pure, so the display text can be unit tested.
 * <p>Money is written with a sign instead of a currency name: silver {@code $100}, gold {@code ₩200} (kokonut keeps
 * its name, {@code 3 코코넛}). The signs are never coloured — a coloured amount reads like another currency.</p>
 */
public final class ShippingTotals {
    public static final String SILVER_SIGN = "$", GOLD_SIGN = "₩";
    private static final TextColor COIN = TextColor.color(0xFFFFFF);

    private final Map<Currency, Double> sums = new EnumMap<>(Currency.class);

    public static ShippingTotals of(Iterable<ShippingEntry> entries) {
        ShippingTotals totals = new ShippingTotals();
        for (ShippingEntry e : entries) totals.add(e.currency(), e.total());
        return totals;
    }

    public void add(Currency currency, double amount) {
        sums.merge(currency, amount, Double::sum);
    }

    public double of(Currency currency) {
        return ShippingEntry.round(currency, sums.getOrDefault(currency, 0.0));
    }

    public boolean isEmpty() {
        for (Currency c : Currency.values()) if (of(c) > 0) return false;
        return true;
    }

    /**
     * {@code text} with every coin sign ($, ₩) in white and the rest in {@code rest} ({@code null}: inherited). The
     * signs are bitmap glyphs (coin pictures), and a glyph is multiplied by its text colour: in the panel's grey the
     * coins turn dark, in any other colour they look like another currency.
     */
    public static Component coins(String text, @Nullable TextColor rest) {
        Component out = Component.empty();
        StringBuilder run = new StringBuilder();
        for (int cp : text.codePoints().toArray()) {
            boolean coin = cp == '$' || cp == 0x20A9;
            if (!coin) { run.appendCodePoint(cp); continue; }
            if (!run.isEmpty()) out = out.append(Component.text(run.toString(), rest));
            run.setLength(0);
            out = out.append(Component.text(new String(Character.toChars(cp)), COIN));
        }
        if (!run.isEmpty()) out = out.append(Component.text(run.toString(), rest));
        return out;
    }

    /** "$192.5", "₩5", "3 코코넛": an exact amount of one currency. */
    public static String money(Currency currency, double amount) {
        return switch (currency) {
            case SILVER -> SILVER_SIGN + currency.format(amount);
            case GOLD -> GOLD_SIGN + currency.format(amount);
            case KOKONUT -> currency.format(amount) + " " + currency.label;
        };
    }

    /** "$23,321": the silver total over the bin, without decimals (rounded down, so it never shows more than it pays). */
    public static String dollars(double silver) {
        return SILVER_SIGN + new DecimalFormat("#,##0").format(Math.floor(silver + 1e-9));
    }

    /** The lines over the bin: silver as "$23,321", then "₩5" and kokonut on their own lines when there are any. */
    public List<String> displayLines() {
        List<String> lines = new ArrayList<>();
        double silver = of(Currency.SILVER);
        if (silver > 0 || isEmpty()) lines.add(dollars(silver));
        for (Currency c : List.of(Currency.GOLD, Currency.KOKONUT)) {
            if (of(c) > 0) lines.add(money(c, of(c)));
        }
        return lines;
    }

    /** "$1,234 · ₩5" for the screen (silver without decimals); "$0" when empty. */
    public String compact() {
        List<String> parts = new ArrayList<>();
        double silver = of(Currency.SILVER);
        if (silver > 0 || isEmpty()) parts.add(dollars(silver));
        for (Currency c : List.of(Currency.GOLD, Currency.KOKONUT)) {
            if (of(c) > 0) parts.add(money(c, of(c)));
        }
        return String.join(" · ", parts);
    }

    /** "$192.5 · ₩5" (exact) for chat and tooltips; "$0" when empty. */
    public String text() {
        List<String> parts = new ArrayList<>();
        for (Currency c : Currency.values()) if (of(c) > 0) parts.add(money(c, of(c)));
        return parts.isEmpty() ? SILVER_SIGN + "0" : String.join(" · ", parts);
    }
}
