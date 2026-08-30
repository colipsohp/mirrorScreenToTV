package com.example.mirrortv.service

/**
 * RenderingControl 服务（PRD §8.3.3）：音量 0..100、静音，映射到系统媒体音量。
 */
class RenderingControlService(
    private val volumeGateway: VolumeGateway,
) {

    interface Listener {
        fun onRenderingChanged()
    }

    @Volatile
    var listener: Listener? = null

    fun getVolume(): Int = volumeGateway.getVolume().coerceIn(0, 100)

    fun setVolume(volume: Int) {
        if (volume < 0 || volume > 100) {
            throw UPnPException(UpnpError.INVALID_ARGS, "Invalid Args")
        }
        volumeGateway.setVolume(volume)
        fire()
    }

    fun getMute(): Boolean = volumeGateway.getMute()

    fun setMute(mute: Boolean) {
        volumeGateway.setMute(mute)
        fire()
    }

    private fun fire() {
        listener?.onRenderingChanged()
    }
}
