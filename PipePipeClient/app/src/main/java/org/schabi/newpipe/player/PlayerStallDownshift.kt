package org.schabi.newpipe.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.smooth.StallPolicy

/**
 * PipePipe Leveler: «Снижать качество при зависаниях». Если видео на медленном интернете
 * зависает (см. [StallPolicy]), переключает его на ступень ниже с того же места, так же как
 * выбор качества в меню. Следующие видео снова идут в выбранном в настройках качестве.
 */
class PlayerStallDownshift(private val player: Player) {
    private val policy = StallPolicy()
    private val handler = Handler(Looper.getMainLooper())
    private var itemUuid: String? = null
    // качество, которое поставили мы: после запуска на нём выбор снова сбрасывается к
    // настройкам, чтобы следующее видео шло в лучшем качестве
    private var pendingClear = false

    private val poll = object : Runnable {
        override fun run() {
            if (!policy.isStalled) {
                return
            }
            if (!player.playWhenReady) { // поставили на паузу — это уже не зависание
                policy.cancelStall()
                return
            }
            if (policy.checkOngoing(now()) && !serverBackoff()) {
                downshift()
                return
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    fun onPlaybackStateChanged(playbackState: Int) {
        if (!enabled()) {
            stopPolling()
            policy.cancelStall()
            return
        }
        val uuid = player.currentMetadata?.uuid
        if (uuid != itemUuid) {
            itemUuid = uuid
            policy.reset(now())
        }
        when (playbackState) {
            com.google.android.exoplayer2.Player.STATE_BUFFERING ->
                if (player.isPrepared && player.playWhenReady && !isLive()) {
                    policy.onStallStart(now())
                    handler.removeCallbacks(poll)
                    handler.postDelayed(poll, POLL_MS)
                } else {
                    policy.cancelStall()
                }

            com.google.android.exoplayer2.Player.STATE_READY -> {
                stopPolling()
                if (pendingClear) {
                    pendingClear = false
                    player.sourceResolver.clearSelectedStream()
                }
                if (player.playWhenReady && policy.onStallEnd(now()) && !serverBackoff()) {
                    downshift()
                }
            }

            else -> {
                stopPolling()
                policy.cancelStall()
            }
        }
    }

    fun onSeek() {
        policy.onSeek(now())
    }

    fun release() {
        stopPolling()
    }

    private fun downshift() {
        stopPolling()
        policy.reset(now())
        val quality = player.currentMetadata?.maybeQuality?.orElse(null) ?: return
        val streams = quality.sortedVideoStreams
        val index = quality.selectedVideoStreamIndex
        if (index < 0 || index >= streams.size) {
            return
        }
        val target = StallPolicy.pickLower(
            streams.map { it.resolution }.toTypedArray(),
            streams.map { it.codec ?: "" }.toTypedArray(),
            index
        )
        if (target < 0) {
            return
        }
        val stream = streams[target]
        player.saveStreamProgressState()
        player.setRecovery()
        player.setSelectedStream(stream)
        pendingClear = true
        player.reloadPlayQueueManager()
        player.binding?.qualityTextView?.text = stream.resolution
        Toast.makeText(
            player.context,
            player.context.getString(R.string.smooth_downshift_toast, stream.resolution),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun enabled(): Boolean {
        val c = player.context
        return PreferenceManager.getDefaultSharedPreferences(c)
            .getBoolean(c.getString(R.string.smooth_downshift_key), true)
    }

    private fun isLive(): Boolean {
        val type = player.currentMetadata?.streamType ?: return false
        return type == StreamType.LIVE_STREAM || type == StreamType.AUDIO_LIVE_STREAM
    }

    // YouTube сам попросил подождать — снижение качества тут не поможет
    private fun serverBackoff(): Boolean = SabrBackoffCoordinator.getInstance().remainingMs > 0L

    private fun stopPolling() {
        handler.removeCallbacks(poll)
    }

    private fun now(): Long = SystemClock.elapsedRealtime()

    private companion object {
        const val POLL_MS = 500L
    }
}
