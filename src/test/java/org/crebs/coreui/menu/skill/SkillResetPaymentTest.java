package org.crebs.coreui.menu.skill;

import org.crebs.coreui.menu.skill.SkillResetPayment.Outcome;
import org.crebs.coreui.menu.skill.SkillResetPayment.Status;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The fee is only kept when the reset was saved. */
class SkillResetPaymentTest {
    private static final class Wallet implements SkillResetPayment.Wallet {
        long balance;
        boolean takeFails, refundFails;

        Wallet(long balance) { this.balance = balance; }

        public boolean take() {
            if (takeFails) throw new IllegalStateException("currency down");
            if (balance < SkillResetPayment.COST) return false;
            balance -= SkillResetPayment.COST;
            return true;
        }

        public void refund(String reason) {
            if (refundFails) throw new IllegalStateException("currency down");
            balance += SkillResetPayment.COST;
        }
    }

    @Test
    void overLimitNeverTakesFeeAndRaceRefunds() {
        Wallet wallet = new Wallet(80);
        wallet.takeFails = true;
        assertEquals(Status.OVER_LIMIT, SkillResetPayment.run(wallet, () -> true, () -> fail("saved")).status());
        wallet.takeFails = false;
        assertEquals(Status.OVER_LIMIT, SkillResetPayment.run(wallet, () -> false, () -> -1).status());
        assertEquals(80, wallet.balance);
    }

    @Test
    void savedResetKeepsTheFee() {
        Wallet wallet = new Wallet(80);
        assertEquals(new Outcome(Status.DONE, 7, null), SkillResetPayment.run(wallet, () -> 7));
        assertEquals(30, wallet.balance);
    }

    @Test
    void shortBalanceNeverReachesTheSave() {
        Wallet wallet = new Wallet(49);
        assertEquals(Status.SHORT, SkillResetPayment.run(wallet, () -> fail("saved without payment")).status());
        assertEquals(49, wallet.balance);
    }

    @Test
    void failedSaveGivesTheFeeBack() {
        Wallet wallet = new Wallet(80);
        Outcome outcome = SkillResetPayment.run(wallet, () -> { throw new java.sql.SQLException("down"); });
        assertEquals(Status.SAVE_FAILED, outcome.status());
        assertInstanceOf(java.sql.SQLException.class, outcome.error());
        assertEquals(80, wallet.balance);
    }

    @Test
    void nothingToResetGivesTheFeeBack() {
        Wallet wallet = new Wallet(80);
        assertEquals(Status.NOTHING, SkillResetPayment.run(wallet, () -> 0).status());
        assertEquals(80, wallet.balance);
    }

    @Test
    void failedPaymentIsNotRefunded() {
        Wallet wallet = new Wallet(80);
        wallet.takeFails = true;
        assertEquals(Status.PAY_FAILED, SkillResetPayment.run(wallet, () -> fail("saved without payment")).status());
        assertEquals(80, wallet.balance);
    }

    @Test
    void failedRefundIsReportedWithBothCauses() {
        Wallet wallet = new Wallet(80);
        wallet.refundFails = true;
        Outcome outcome = SkillResetPayment.run(wallet, () -> { throw new java.sql.SQLException("down"); });
        assertEquals(Status.REFUND_FAILED, outcome.status());
        assertEquals(1, outcome.error().getSuppressed().length);
    }
}
