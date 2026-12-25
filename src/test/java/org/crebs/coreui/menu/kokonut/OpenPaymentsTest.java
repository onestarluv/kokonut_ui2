package org.crebs.coreui.menu.kokonut;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** A payment ends in exactly one of: goods handed over, or money given back. */
class OpenPaymentsTest {
    private static final Logger LOG = Logger.getAnonymousLogger();
    static { LOG.setUseParentHandlers(false); }

    private final OpenPayments payments = new OpenPayments();
    private final AtomicInteger refunds = new AtomicInteger();

    private void close() { payments.close(5, TimeUnit.SECONDS, LOG); }

    @Test
    void handedOverPaymentIsNotRefunded() {
        long id = payments.newId();
        payments.paid(id, "x", refunds::incrementAndGet);
        assertTrue(payments.settle(id));
        assertFalse(payments.settle(id));
        close();
        assertEquals(0, refunds.get());
    }

    @Test
    void stopRefundsOnceAndTheLateHandOverIsRefused() {
        long id = payments.newId();
        payments.paid(id, "x", refunds::incrementAndGet);
        close();
        close();
        assertEquals(1, refunds.get());
        assertFalse(payments.settle(id));
    }

    @Test
    void stopWaitsForARunningPayment() throws Exception {
        CountDownLatch started = new CountDownLatch(1), go = new CountDownLatch(1);
        Thread worker = new Thread(() -> {
            assertTrue(payments.begin());
            started.countDown();
            try { go.await(); } catch (InterruptedException e) { return; }
            payments.paid(payments.newId(), "x", refunds::incrementAndGet);
            payments.end();
        });
        worker.start();
        started.await();
        Thread stop = new Thread(this::close);
        stop.start();
        Thread.sleep(50);
        assertEquals(0, refunds.get());
        go.countDown();
        stop.join(5000);
        worker.join(5000);
        assertEquals(1, refunds.get());
    }

    @Test
    void nothingStartsAfterStopAndAPaymentThatCameTooLateIsRefundedAtOnce() {
        assertTrue(payments.begin());
        payments.close(1, TimeUnit.MILLISECONDS, LOG);
        assertFalse(payments.begin());
        payments.paid(payments.newId(), "x", refunds::incrementAndGet);
        assertEquals(1, refunds.get());
    }

    @Test
    void oneFailedRefundDoesNotStopTheOthers() {
        payments.paid(payments.newId(), "x", () -> { throw new IllegalStateException("currency down"); });
        payments.paid(payments.newId(), "y", refunds::incrementAndGet);
        close();
        assertEquals(1, refunds.get());
    }
}
