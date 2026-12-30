package com.yangyuanlife.tvsrv.tv

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

data class DiscoveredServer(
    val name: String,
    val address: String,
    val port: Int,
    val id: String
)

/** 局域网 UDP 广播发现 TVSrv 服务端，免手工输入地址。 */
object ServerDiscovery {
    private const val DISCOVER_PORT = 8898
    private const val MAGIC = "TVSRV_DISCOVER"

    fun discover(context: Context, timeoutMs: Long = 2200): List<DiscoveredServer> {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = try {
            wifi?.createMulticastLock("TVSrvDiscovery")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (_: Exception) {
            null
        }
        val socket = DatagramSocket(0).apply {
            broadcast = true
            reuseAddress = true
            soTimeout = 250
        }
        val found = LinkedHashMap<String, DiscoveredServer>()
        try {
            val payload = MAGIC.toByteArray(Charsets.UTF_8)
            val target = InetAddress.getByName("255.255.255.255")
            val deadline = System.currentTimeMillis() + timeoutMs
            var lastSend = 0L
            while (System.currentTimeMillis() < deadline) {
                if (System.currentTimeMillis() - lastSend >= 700) {
                    socket.send(DatagramPacket(payload, payload.size, target, DISCOVER_PORT))
                    lastSend = System.currentTimeMillis()
                }
                val buf = ByteArray(1024)
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val o = JSONObject(text)
                    val name = o.optString("name")
                    val addr = o.optString("address")
                    if (name.startsWith("TVSrv") &&
                        (addr.startsWith("http://") || addr.startsWith("https://"))
                    ) {
                        found[addr.trimEnd('/')] = DiscoveredServer(
                            name = name,
                            address = addr.trimEnd('/'),
                            port = o.optInt("port", 8899),
                            id = o.optString("id")
                        )
                    }
                } catch (_: SocketTimeoutException) {
                    // 等待下一段广播窗口
                } catch (_: Exception) {
                    // 忽略非 TVSrv 的 UDP 包
                }
            }
        } catch (_: Exception) {
            // 无网络或权限受限时直接返回空列表，由用户手动填写地址
        } finally {
            try { socket.close() } catch (_: Exception) {}
            try { if (lock?.isHeld == true) lock.release() } catch (_: Exception) {}
        }
        return found.values.toList()
    }
}
