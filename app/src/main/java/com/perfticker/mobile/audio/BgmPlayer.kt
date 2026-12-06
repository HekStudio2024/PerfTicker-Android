package com.perfticker.mobile.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log

/**
 * 内置背景音乐（BGM）管理器。
 *
 * 曲目全部打包在 assets/bgm 下，用 MediaPlayer 循环播放。
 * 设计要点：
 *  - 懒加载：只有用户开启 BGM 时才初始化 MediaPlayer，不拖慢启动
 *  - 音量为「背景」级别（0.35），不盖过系统提示音
 *  - 跟随 Activity 生命周期：onPause 暂停，onResume 恢复（由界面层调用）
 *  - 所有异常都吞掉并降级为静音，绝不影响主功能
 */
class BgmPlayer(private val context: Context) {

    /** 内置曲目表。新增音乐只需把文件放进 assets/bgm 并在这里登记。 */
    data class Track(
        val id: String,
        val title: String,
        val asset: String,
        val artist: String = "",
        /** 大致时长，仅用于界面展示 */
        val durationHint: String = ""
    )

    companion object {
        private const val TAG = "PerfTickerBgm"
        private const val VOLUME = 0.35f

        val TRACKS = listOf(
            Track("title", "Title", "bgm/title.mp3", "内置曲目", "5:25")
        )

        fun trackById(id: String): Track = TRACKS.firstOrNull { it.id == id } ?: TRACKS.first()
    }

    private var player: MediaPlayer? = null
    private var loadedAsset: String? = null

    /** 用户是否开启 BGM（与设置项同步）。 */
    var enabled: Boolean = false
        private set

    /** 当前曲目 id。 */
    var currentTrackId: String = TRACKS.first().id
        private set

    /** 当前是否处于「因为界面不可见而临时暂停」状态。 */
    private var pausedForLifecycle = false

    fun tracks(): List<Track> = TRACKS

    val isPlaying: Boolean
        get() = try {
            player?.isPlaying == true
        } catch (e: Exception) {
            false
        }

    /**
     * 应用设置：是否启用 + 选哪首。
     * 重复调用是安全的（相同配置不会重播）。
     */
    fun apply(enabled: Boolean, trackId: String) {
        val changedTrack = trackId != currentTrackId
        this.enabled = enabled
        this.currentTrackId = trackId

        if (!enabled) {
            stop()
            return
        }
        if (changedTrack || player == null) {
            start(restart = changedTrack)
        } else if (!pausedForLifecycle && !isPlaying) {
            // 之前被暂停（非生命周期原因），恢复
            safe { player?.start() }
        }
    }

    /** 开始/切换曲目。restart=false 时若已在播放则不打断。 */
    private fun start(restart: Boolean) {
        val track = trackById(currentTrackId)
        if (!restart && player != null && loadedAsset == track.asset) {
            safe { player?.start() }
            return
        }
        stop()
        try {
            val afd: AssetFileDescriptor = context.assets.openFd(track.asset)
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = true
            mp.setVolume(VOLUME, VOLUME)
            mp.setOnPreparedListener {
                if (enabled && !pausedForLifecycle) safe { it.start() }
            }
            mp.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                true // 已处理，不再回调
            }
            mp.prepareAsync()
            player = mp
            loadedAsset = track.asset
        } catch (e: Exception) {
            Log.w(TAG, "start bgm failed", e)
            player = null
            loadedAsset = null
        }
    }

    private fun stop() {
        safe {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        player = null
        loadedAsset = null
    }

    /** Activity 进入后台：暂停播放但不改变用户设置。 */
    fun onPause() {
        pausedForLifecycle = true
        safe { if (player?.isPlaying == true) player?.pause() }
    }

    /** Activity 回到前台：若用户已开启则继续。 */
    fun onResume() {
        pausedForLifecycle = false
        if (enabled) {
            if (player == null) start(restart = false) else safe { player?.start() }
        }
    }

    fun release() {
        enabled = false
        stop()
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "bgm op failed", e)
        }
    }
}
