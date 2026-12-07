package com.customworldgen.client.live;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The notice's button counts down before it can be pressed. Rounding the wrong way would either show
 * "OK (0)" for a twentieth of a second or let the button be pressed a second early, which defeats the
 * point of making someone wait.
 */
class BetaNoticeCountdownTest {

    @Test
    void theFullWaitReadsAsFiveSeconds() {
        assertEquals(5, BetaNoticeScreen.secondsRemaining(100));
    }

    @Test
    void partSecondsRoundUp() {
        assertEquals(5, BetaNoticeScreen.secondsRemaining(81));
        assertEquals(4, BetaNoticeScreen.secondsRemaining(80));
        assertEquals(1, BetaNoticeScreen.secondsRemaining(1));
    }

    /** Only a genuinely finished countdown reads as zero, which is what enables the button. */
    @Test
    void zeroOnlyWhenFinished() {
        assertEquals(0, BetaNoticeScreen.secondsRemaining(0));
    }
}
