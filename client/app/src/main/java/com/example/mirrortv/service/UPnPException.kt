package com.example.mirrortv.service

/** UPnP 错误（映射到 SOAP Fault 的 errorCode）。 */
class UPnPException(val errorCode: Int, message: String) : RuntimeException(message)

/** UPnP 标准错误码（PRD §8.3）。 */
object UpnpError {
    const val INVALID_ACTION = 401
    const val INVALID_ARGS = 402
    const val ACTION_FAILED = 501
    const val TRANSITION_NOT_AVAILABLE = 701
    const val PLAYBACK_STOPPED = 704
    const val INVALID_CURRENT_URI = 716
    const val INVALID_NEXT_URI = 717
    const val INVALID_INSTANCE_ID = 718
}
