package org.crebs.coreui.menu.kokonut;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Money that was taken (or is owed back) while the goods are not handed over yet. The hand-over runs in a later task
 * on the main thread, and a stopping server never runs that task: {@link #close} gives those payments back instead.
 * Every payment is settled exactly once, by whoever {@link #settle settles} it first. Thread-safe; knows nothing of
 * Kokonut-Core, so it can be loaded without it.
 */
final class OpenPayments {
    private record Payment(String what, Runnable refund) {}

    private final Map<Long, Payment> open = new LinkedHashMap<>();
    private long nextId = 1;
    private int working;
    private boolean closing, closed;

    /** A worker starts a currency call; false when the server is stopping (do nothing then). */
    synchronized boolean begin() {
        if (closing) return false;
        working++;
        return true;
    }

    synchronized void end() {
        working--;
        notifyAll();
    }

    synchronized long newId() {
        return nextId++;
    }

    /** The money of payment {@code id} is taken. After {@link #close} it is given back right here. */
    void paid(long id, String what, Runnable refund) {
        synchronized (this) {
            if (!closed) {
                open.put(id, new Payment(what, refund));
                return;
            }
        }
        refund.run();
    }

    /** True for the one caller that may hand over the goods (or give the money back) for this payment. */
    synchronized boolean settle(long id) {
        return open.remove(id) != null;
    }

    /** Stops new calls, waits for the running ones, then gives back everything that was not handed over. */
    void close(long timeout, TimeUnit unit, Logger log) {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        List<Payment> left;
        synchronized (this) {
            closing = true;
            try {
                while (working > 0) {
                    long millis = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                    if (millis <= 0) break;
                    wait(millis);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            closed = true;
            left = new ArrayList<>(open.values());
            open.clear();
        }
        for (Payment payment : left) {
            try {
                payment.refund.run();
                log.info("Server stopped before hand-over, money given back: " + payment.what);
            } catch (Throwable failure) {
                log.log(Level.SEVERE, "Server stopped before hand-over and the refund failed, give it back by hand: " + payment.what, failure);
            }
        }
    }
}
