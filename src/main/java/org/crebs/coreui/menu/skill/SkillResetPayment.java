package org.crebs.coreui.menu.skill;

/**
 * Order of a paid 숙련도 reset: take the fee → save the reset → give the fee back when the save failed or there was
 * nothing to reset. One blocking call without Bukkit or Core types, so it runs as a whole off the main thread
 * ({@code menu/kokonut/SkillResets}) and is tested offline.
 */
public final class SkillResetPayment {
    public static final long COST = 50;

    public enum Status {
        /** Paid and saved. */
        DONE, OVER_LIMIT,
        /** The balance was short; nothing was taken. */
        SHORT,
        /** Nothing was learned any more; the fee was given back. */
        NOTHING,
        /** The payment threw. Whether it was booked is unknown (see Core's currency audit), so nothing is refunded. */
        PAY_FAILED,
        /** The reset was not saved; the fee was given back. */
        SAVE_FAILED,
        /** The reset did not happen and the fee could not be given back: an operator has to. */
        REFUND_FAILED
    }

    /** {@code points}: given back to the player ({@link Status#DONE} only); {@code error}: what failed, or null. */
    public record Outcome(Status status, int points, Throwable error) {
    }

    public interface Wallet {
        /** Takes the fee; false when the balance is short. */
        boolean take();

        void refund(String reason);
    }

    @FunctionalInterface
    public interface Save {
        /** Resets the skill where it is stored and returns the points given back; 0 when nothing was learned. */
        int reset() throws Exception;
    }

    private SkillResetPayment() {
    }

    public static Outcome run(Wallet wallet, Save save) {
        return run(wallet, () -> false, save);
    }

    @FunctionalInterface
    public interface LimitCheck {
        boolean blocked() throws Exception;
    }

    public static Outcome run(Wallet wallet, LimitCheck check, Save save) {
        try {
            if (check.blocked()) return new Outcome(Status.OVER_LIMIT, 0, null);
            if (!wallet.take()) return new Outcome(Status.SHORT, 0, null);
        } catch (Exception | LinkageError failure) {
            return new Outcome(Status.PAY_FAILED, 0, failure);
        }
        try {
            int points = save.reset();
            if (points < 0) return refund(wallet, Status.OVER_LIMIT, "등록 가축 한도 초과", null);
            return points > 0 ? new Outcome(Status.DONE, points, null)
                    : refund(wallet, Status.NOTHING, "초기화할 기술 없음", null);
        } catch (Exception | LinkageError failure) {
            return refund(wallet, Status.SAVE_FAILED, "저장 실패", failure);
        }
    }

    private static Outcome refund(Wallet wallet, Status status, String reason, Throwable cause) {
        try {
            wallet.refund(reason);
            return new Outcome(status, 0, cause);
        } catch (Exception | LinkageError failure) {
            if (cause != null) failure.addSuppressed(cause);
            return new Outcome(Status.REFUND_FAILED, 0, failure);
        }
    }
}
