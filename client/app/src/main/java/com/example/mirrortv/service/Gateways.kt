package com.example.mirrortv.service

/**
 * 播放器网关抽象：把 AVTransport 状态机与具体播放器解耦，
 * 便于 JVM 单元测试（Fake 实现）。
 */
interface PlaybackGateway {
    /** 预加载媒体（异步，不阻塞）。 */
    fun prepare(uri: String, requestHeaders: Map<String, String>)

    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)

    fun currentPositionMs(): Long
    fun durationMs(): Long
    fun isReady(): Boolean
    fun isPlaying(): Boolean
    fun release()
}

/** 音量网关抽象：RenderingControl 与具体音频系统解耦。 */
interface VolumeGateway {
    /** 0..100 */
    fun getVolume(): Int
    fun setVolume(volume: Int)
    fun getMute(): Boolean
    fun setMute(mute: Boolean)
}
