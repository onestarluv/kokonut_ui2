package org.crebs.coreui.menu.shipping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stacks that left the bins for a sale whose payment is not settled yet, so a stopping server can put the unpaid ones
 * back into the file. A stack whose payment is running is never put back: it may already be paid. Thread-safe.
 */
final class OpenSales {
    private enum State { WAITING, PAYING, FAILED }

    private record Sale(ShippingEntry entry, State state) {}

    /** What {@link #close} found: stacks to keep, and stacks whose payment was still running (paid or not, unknown). */
    record Left(List<ShippingEntry> unpaid, List<ShippingEntry> unknown) {}

    private final Map<Long, Sale> sales = new LinkedHashMap<>();

    synchronized void open(List<ShippingEntry> entries) {
        put(entries, State.WAITING);
    }

    /** Right before paying {@code part}; false when {@link #close} already took it back (do not pay then). */
    synchronized boolean paying(List<ShippingEntry> part) {
        for (ShippingEntry e : part) if (!sales.containsKey(e.id())) return false;
        put(part, State.PAYING);
        return true;
    }

    synchronized void paid(List<ShippingEntry> part) {
        for (ShippingEntry e : part) sales.remove(e.id());
    }

    synchronized void failed(List<ShippingEntry> part) {
        for (ShippingEntry e : part) if (sales.containsKey(e.id())) sales.put(e.id(), new Sale(e, State.FAILED));
    }

    /** Removes {@code failed} stacks to put them back into the bins; only those {@link #close} did not take. */
    synchronized List<ShippingEntry> takeBack(List<ShippingEntry> failed) {
        List<ShippingEntry> mine = new ArrayList<>();
        for (ShippingEntry e : failed) if (sales.remove(e.id()) != null) mine.add(e);
        return mine;
    }

    /** Takes everything: nothing that was still waiting is paid after this. */
    synchronized Left close() {
        Left left = new Left(new ArrayList<>(), new ArrayList<>());
        for (Sale s : sales.values()) (s.state == State.PAYING ? left.unknown : left.unpaid).add(s.entry);
        sales.clear();
        return left;
    }

    private void put(List<ShippingEntry> entries, State state) {
        for (ShippingEntry e : entries) sales.put(e.id(), new Sale(e, state));
    }
}
