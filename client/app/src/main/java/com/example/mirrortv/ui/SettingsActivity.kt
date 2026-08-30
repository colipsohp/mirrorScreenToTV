package com.example.mirrortv.ui

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.mirrortv.databinding.ActivitySettingsBinding
import com.example.mirrortv.engine.CastEngine

/**
 * 设置页（PRD §10.2）：设备名称、网络信息、恢复默认。
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.etDeviceName.setText(CastEngine.config.deviceName)

        binding.btnSave.setOnClickListener {
            val name = binding.etDeviceName.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "设备名称不能为空", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            CastEngine.setDeviceName(name)
            Toast.makeText(this, "已保存，设备将重新广播", Toast.LENGTH_SHORT).show()
            finish()
        }

        binding.tvNetworkInfo.text = buildNetworkInfo()

        binding.btnReset.setOnClickListener {
            CastEngine.resetConfig()
            binding.etDeviceName.setText(CastEngine.config.deviceName)
            Toast.makeText(this, "已恢复默认", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun buildNetworkInfo(): String {
        val wifi = getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ssid = wifi.connectionInfo?.ssid ?: ""
        return "IP: ${CastEngine.config.lanIp}\nSSID: $ssid"
    }
}
