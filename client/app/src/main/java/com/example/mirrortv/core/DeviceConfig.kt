package com.example.mirrortv.core

import android.content.Context
import java.util.UUID

/**
 * 设备配置：设备名称、设备 UUID、HTTP 端口、LAN IP。
 * 持久化到 SharedPreferences；UUID 首次生成后保持不变（PRD §8.2）。
 */
class DeviceConfig(context: Context) {

    private val prefs = context.getSharedPreferences("mirror_tv_config", Context.MODE_PRIVATE)

    /** 设备 UUID（形如 uuid:xxxx），首次运行生成并持久化。 */
    val deviceUuid: String
        get() {
            prefs.getString(KEY_UUID, null)?.let { return it }
            val uuid = "uuid:" + UUID.randomUUID()
            prefs.edit().putString(KEY_UUID, uuid).apply()
            return uuid
        }

    /** 设备名称（friendlyName）。 */
    var deviceName: String
        get() = prefs.getString(KEY_NAME, DEFAULT_NAME) ?: DEFAULT_NAME
        set(value) {
            val v = value.trim().ifEmpty { DEFAULT_NAME }
            prefs.edit().putString(KEY_NAME, v).apply()
        }

    /** HTTP 服务器实际端口。 */
    var port: Int
        get() = prefs.getInt(KEY_PORT, 0)
        set(value) {
            prefs.edit().putInt(KEY_PORT, value).apply()
        }

    /** 当前 LAN IPv4。 */
    var lanIp: String
        get() = prefs.getString(KEY_IP, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_IP, value).apply()
        }

    fun reset() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_UUID = "device_uuid"
        private const val KEY_NAME = "device_name"
        private const val KEY_PORT = "http_port"
        private const val KEY_IP = "lan_ip"

        const val DEFAULT_NAME = "客厅电视"
        const val DEFAULT_PORT = 8090
    }
}
