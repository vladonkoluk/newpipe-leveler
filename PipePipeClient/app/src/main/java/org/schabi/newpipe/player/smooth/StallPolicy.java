package org.schabi.newpipe.player.smooth;

import java.util.ArrayDeque;

/**
 * Когда снижать качество из-за зависаний. Чистая Java (время передаётся снаружи), чтобы
 * проверять обычными тестами.
 *
 * <p>Снижаем на ступень, если видео во время просмотра остановилось на подгрузку
 * <ul>
 *     <li>одной остановкой дольше {@link #LONG_STALL_MS}, или</li>
 *     <li>{@link #STALLS_IN_WINDOW} раза за {@link #WINDOW_MS} (каждая не короче
 *     {@link #MIN_STALL_MS}).</li>
 * </ul>
 * Не считаем подгрузку при запуске, после перемотки и сразу после смены качества
 * ({@link #GRACE_MS}): там она есть всегда и от скорости интернета почти не зависит.</p>
 */
public final class StallPolicy {
    public static final long LONG_STALL_MS = 5_000;
    public static final long MIN_STALL_MS = 700;
    public static final long WINDOW_MS = 60_000;
    public static final int STALLS_IN_WINDOW = 2;
    public static final long GRACE_MS = 10_000;
    public static final long SEEK_GRACE_MS = 4_000;

    private final ArrayDeque<Long> stalls = new ArrayDeque<>();
    private long stallStart = -1;
    private long graceUntil;

    /** Новое видео, первый запуск или наша смена качества: всё сначала. */
    public void reset(final long now) {
        stalls.clear();
        stallStart = -1;
        graceUntil = now + GRACE_MS;
    }

    /** Перемотка: подгрузку сразу после неё не считаем. */
    public void onSeek(final long now) {
        stallStart = -1;
        graceUntil = Math.max(graceUntil, now + SEEK_GRACE_MS);
    }

    /** Видео остановилось на подгрузку (идёт воспроизведение, не пауза). */
    public void onStallStart(final long now) {
        if (stallStart < 0) {
            stallStart = now;
        }
    }

    /** Остановка прервалась не из-за сети (пауза, конец, ошибка) — не считаем её. */
    public void cancelStall() {
        stallStart = -1;
    }

    public boolean isStalled() {
        return stallStart >= 0;
    }

    /**
     * Видео снова играет.
     *
     * @return снизить ли качество
     */
    public boolean onStallEnd(final long now) {
        if (stallStart < 0) {
            return false;
        }
        final long start = stallStart;
        stallStart = -1;
        if (start < graceUntil || now - start < MIN_STALL_MS) {
            return false;
        }
        stalls.addLast(now);
        while (!stalls.isEmpty() && now - stalls.peekFirst() > WINDOW_MS) {
            stalls.removeFirst();
        }
        return stalls.size() >= STALLS_IN_WINDOW;
    }

    /**
     * Проверка во время остановки.
     *
     * @return снизить ли качество, не дожидаясь конца остановки
     */
    public boolean checkOngoing(final long now) {
        return stallStart >= 0 && stallStart >= graceUntil && now - stallStart >= LONG_STALL_MS;
    }

    /**
     * Высота кадра из подписи качества: «1080p60 HDR» → 1080; −1, если не понять.
     */
    public static int heightOf(final String resolution) {
        if (resolution == null) {
            return -1;
        }
        int i = 0;
        int h = 0;
        while (i < resolution.length() && Character.isDigit(resolution.charAt(i))) {
            h = h * 10 + (resolution.charAt(i) - '0');
            i++;
        }
        return i == 0 ? -1 : h;
    }

    /** Семейство кодека: «av01.0.08M.08» → «av01», «vp09…» → «vp09», «avc1…» → «avc1». */
    public static String codecFamily(final String codec) {
        if (codec == null || codec.isEmpty()) {
            return "";
        }
        final int dot = codec.indexOf('.');
        return (dot < 0 ? codec : codec.substring(0, dot)).toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Ступенью ниже: среди качеств с меньшей высотой кадра — самое высокое, при равной
     * высоте — тот же кодек, что сейчас.
     *
     * @return индекс в {@code resolutions}, или −1, если ниже некуда
     */
    public static int pickLower(final String[] resolutions, final String[] codecs,
                                final int current) {
        final int curH = heightOf(resolutions[current]);
        if (curH <= 0) {
            return -1;
        }
        final String family = codecFamily(codecs[current]);
        int best = -1;
        int bestH = -1;
        boolean bestSameCodec = false;
        for (int i = 0; i < resolutions.length; i++) {
            final int h = heightOf(resolutions[i]);
            if (h <= 0 || h >= curH) {
                continue;
            }
            final boolean same = family.equals(codecFamily(codecs[i]));
            if (h > bestH || h == bestH && same && !bestSameCodec) {
                best = i;
                bestH = h;
                bestSameCodec = same;
            }
        }
        return best;
    }
}
