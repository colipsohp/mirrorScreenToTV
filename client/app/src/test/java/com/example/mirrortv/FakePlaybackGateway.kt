package com.example.mirrortv

import com.example.mirrortv.service.PlaybackGateway
import com.example.mirrortv.service.VolumeGateway

/** 测试用假播放器网关。 */
open class FakePlaybackGateway : PlaybackGateway, VolumeGateway {
    var preparedUri: String? = null
    var playCount = 0
    var pauseCount = 0
    var stopCount = 0
    var lastSeek = -1L
    var positionMs = 0L
    var durationMs = 120_000L
    var volumeLevel = 50
    var muted = false
    var released = false

    override fun prepare(uri: String, requestHeaders: Map<String, String>) {
        preparedUri = uri
        positionMs = 0
    }

    override fun play() {
        playCount++
    }

    override fun pause() {
        pauseCount++
    }

    override fun stop() {
        stopCount++
    }

    override fun seekTo(positionMs: Long) {
        lastSeek = positionMs
    }

    override fun currentPositionMs(): Long = positionMs

    override fun durationMs(): Long = durationMs

    override fun isReady(): Boolean = preparedUri != null

    override fun isPlaying(): Boolean = playCount > pauseCount

    override fun release() {
        released = true
    }

    override fun getVolume(): Int = volumeLevel

    override fun setVolume(volume: Int) {
        volumeLevel = volume
    }

    override fun getMute(): Boolean = muted

    override fun setMute(mute: Boolean) {
        muted = mute
    }
}
