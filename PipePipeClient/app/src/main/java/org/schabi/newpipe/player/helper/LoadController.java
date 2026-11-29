package org.schabi.newpipe.player.helper;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.DefaultLoadControl;
import com.google.android.exoplayer2.upstream.DefaultAllocator;

import org.schabi.newpipe.R;

public class LoadController extends DefaultLoadControl {

    // PipePipe Leveler: «Большой запас видео» — грузить до 4 минут вперёд (обычно 50 с),
    // но не больше 96 МБ в памяти; после зависания продолжать, только набрав 8 с запаса
    // (обычно 5 с), чтобы не останавливаться снова через секунду
    private static final int BIG_MIN_BUFFER_MS = 60_000;
    private static final int BIG_MAX_BUFFER_MS = 240_000;
    private static final int BIG_AFTER_REBUFFER_MS = 8_000;
    private static final int BIG_TARGET_BYTES = 96 * 1024 * 1024;

    public static final String TAG = "LoadController";
    private boolean preloadingEnabled = true;

    public LoadController() {
        super();
    }

    private LoadController(final boolean big) {
        super(new DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
                big ? BIG_MIN_BUFFER_MS : DEFAULT_MIN_BUFFER_MS,
                big ? BIG_MAX_BUFFER_MS : DEFAULT_MAX_BUFFER_MS,
                DEFAULT_BUFFER_FOR_PLAYBACK_MS,
                big ? BIG_AFTER_REBUFFER_MS : DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                big ? BIG_TARGET_BYTES : DEFAULT_TARGET_BUFFER_BYTES,
                DEFAULT_PRIORITIZE_TIME_OVER_SIZE_THRESHOLDS,
                DEFAULT_BACK_BUFFER_DURATION_MS,
                DEFAULT_RETAIN_BACK_BUFFER_FROM_KEYFRAME);
    }

    public LoadController(@NonNull final Context context) {
        this(PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.smooth_big_buffer_key), true));
    }

    @Override
    public void onPrepared() {
        preloadingEnabled = true;
        super.onPrepared();
    }

    @Override
    public void onStopped() {
        preloadingEnabled = true;
        super.onStopped();
    }

    @Override
    public void onReleased() {
        preloadingEnabled = true;
        super.onReleased();
    }

    @Override
    public boolean shouldContinueLoading(final long playbackPositionUs,
                                         final long bufferedDurationUs,
                                         final float playbackSpeed) {
        if (!preloadingEnabled) {
            return false;
        }
        return super.shouldContinueLoading(
                playbackPositionUs, bufferedDurationUs, playbackSpeed);
    }

    public void disablePreloadingOfCurrentTrack() {
        preloadingEnabled = false;
    }
}
