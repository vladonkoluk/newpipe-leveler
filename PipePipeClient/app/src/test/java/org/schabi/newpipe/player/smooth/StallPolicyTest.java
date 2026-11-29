package org.schabi.newpipe.player.smooth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Когда снижать качество из-за зависаний и до какого. */
public class StallPolicyTest {

    private static StallPolicy started() {
        final StallPolicy p = new StallPolicy();
        p.reset(0);
        return p;
    }

    /** Остановка с from до to (мс); результат — снижать ли качество по её окончании. */
    private static boolean stall(final StallPolicy p, final long from, final long to) {
        p.onStallStart(from);
        return p.onStallEnd(to);
    }

    @Test
    public void singleShortStallDoesNotDownshift() {
        final StallPolicy p = started();
        assertFalse(stall(p, 20_000, 22_000));
    }

    @Test
    public void twoStallsWithinMinuteDownshift() {
        final StallPolicy p = started();
        assertFalse(stall(p, 20_000, 21_500));
        assertTrue(stall(p, 50_000, 51_000));
    }

    @Test
    public void stallsFarApartDoNotDownshift() {
        final StallPolicy p = started();
        assertFalse(stall(p, 20_000, 21_500));
        assertFalse(stall(p, 90_000, 91_500));
    }

    @Test
    public void veryShortHiccupsAreIgnored() {
        final StallPolicy p = started();
        assertFalse(stall(p, 20_000, 20_300));
        assertFalse(stall(p, 30_000, 30_300));
        assertFalse(stall(p, 40_000, 40_300));
    }

    @Test
    public void longStallDownshiftsWhileStillStalled() {
        final StallPolicy p = started();
        p.onStallStart(20_000);
        assertFalse(p.checkOngoing(24_000));
        assertTrue(p.checkOngoing(25_000));
    }

    @Test
    public void startupAndSeekBufferingIsNotCounted() {
        final StallPolicy p = started();
        // сразу после запуска
        p.onStallStart(1_000);
        assertFalse(p.checkOngoing(9_000));
        assertFalse(p.onStallEnd(9_000));
        // сразу после перемотки
        p.onSeek(30_000);
        assertFalse(stall(p, 30_500, 33_000));
        p.onSeek(40_000);
        p.onStallStart(41_000);
        assertFalse(p.checkOngoing(50_000));
        assertFalse(p.onStallEnd(50_000));
    }

    @Test
    public void pauseCancelsStall() {
        final StallPolicy p = started();
        p.onStallStart(20_000);
        p.cancelStall();
        assertFalse(p.isStalled());
        assertFalse(p.checkOngoing(60_000));
        assertFalse(p.onStallEnd(60_000));
    }

    @Test
    public void resetForgetsPreviousStalls() {
        final StallPolicy p = started();
        assertFalse(stall(p, 20_000, 21_500));
        p.reset(30_000); // новое видео
        assertFalse(stall(p, 45_000, 46_500));
    }

    @Test
    public void heightOfParsesLabels() {
        assertEquals(1080, StallPolicy.heightOf("1080p60 HDR"));
        assertEquals(720, StallPolicy.heightOf("720p"));
        assertEquals(144, StallPolicy.heightOf("144p"));
        assertEquals(-1, StallPolicy.heightOf("auto"));
        assertEquals(-1, StallPolicy.heightOf(null));
    }

    @Test
    public void pickLowerTakesNextStepPreferringSameCodec() {
        final String[] res = {"1080p60", "1080p", "720p60", "720p", "720p", "480p", "360p"};
        final String[] codec = {"av01.0.09M.08", "vp09.00.40.08", "av01.0.05M.08",
                "avc1.4d401f", "vp09.00.31.08", "vp09.00.30.08", "avc1.4d401e"};
        // с 1080p VP9 — на 720p, и тоже VP9
        assertEquals(4, StallPolicy.pickLower(res, codec, 1));
        // с 1080p60 AV1 — на 720p60 AV1
        assertEquals(2, StallPolicy.pickLower(res, codec, 0));
        // с 720p — на 480p
        assertEquals(5, StallPolicy.pickLower(res, codec, 3));
        // ниже 360p некуда
        assertEquals(-1, StallPolicy.pickLower(res, codec, 6));
    }
}
