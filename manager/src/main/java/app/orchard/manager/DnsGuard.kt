package app.orchard.manager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 私有 DNS 去广告。
 *
 * 不改电视上的任何应用，只把系统的「私有 DNS」指到 AdGuard 的 DoT 服务器（853 端口）。
 * 开机广告、桌面推荐位、应用内广告请求大多要解析自家域名，解析不到就拉不下来——
 * 这也是唯一不用停用系统组件就能压住开机广告的办法（TCL/雷鸟那种广告由 cyberui 自己拉的机器尤其有用）。
 *
 * 三条自保：
 * 1. 开之前先在电视上 ping 这台 DNS，连不上就不开（否则开完整台电视没网）；
 * 2. 设完回读 settings，没写进去就按原值还原；
 * 3. 再验一次域名解析，解析不通说明这台固件走不了 DoT，同样还原。
 */
internal object DnsGuard {
    /** AdGuard 公共 DoT。不带过滤的普通 DNS 是 `dns.adguard.com`，这里的 -dns- 那台才拦广告。 */
    const val HOST = "dns.adguard-dns.com"
    private const val KEY_MODE = "private_dns_mode"
    private const val KEY_SPEC = "private_dns_specifier"
    private const val KEY_HOSTS = "private_dns_default_mode"

    data class State(val mode: String, val spec: String) {
        val on: Boolean get() = spec.equals(HOST, ignoreCase = true) && mode.equals("hostname", ignoreCase = true)

        /** 电视上原本就有别的私有 DNS（用户自己设的），别直接盖掉。 */
        val foreign: Boolean get() = spec.isNotBlank() && !spec.equals(HOST, ignoreCase = true)
    }

    suspend fun status(client: AdbClient): State = withContext(Dispatchers.IO) {
        State(mode = read(client, KEY_MODE), spec = read(client, KEY_SPEC))
    }

    private suspend fun read(client: AdbClient, key: String): String =
        runCatching { client.shell("settings get global $key", 12000) }
            .getOrDefault("")
            .trim()
            .let { if (it.isEmpty() || it == "null") "" else it }

    private suspend fun put(client: AdbClient, key: String, value: String) =
        runCatching { client.shell("settings put global $key $value", 12000) }

    private suspend fun clear(client: AdbClient, key: String) =
        runCatching { client.shell("settings delete global $key", 12000) }

    /** 电视够不够得着这台 DNS：true/false；固件里没 ping 命令就返回 null（跳过预探测）。 */
    private suspend fun reachable(client: AdbClient, host: String): Boolean? {
        val out = runCatching { client.shell("ping -c 1 -W 3 $host", 14000) }.getOrDefault("")
        if (out.isBlank()) return null
        if (out.contains("not found", true) || out.contains("Unknown command", true)) return null
        if (out.contains("100% packet loss") || out.contains("unreachable", true)) return false
        return out.contains("bytes from") || out.contains("1 received") || out.contains("0% packet loss")
    }

    /** 设完之后域名解析还通不通——不通说明这台固件走不了 DoT，必须还原。 */
    private suspend fun resolverOk(client: AdbClient, probeHost: String = "www.baidu.com"): Boolean {
        val out = runCatching { client.shell("ping -c 1 -W 4 $probeHost", 18000) }.getOrDefault("")
        if (out.isBlank()) return true // 没有 ping 就只能信 settings 回读
        if (out.contains("not found", true) || out.contains("Unknown command", true)) return true
        return out.contains("bytes from") || out.contains("1 received") || out.contains("0% packet loss")
    }

    suspend fun enable(client: AdbClient, onLog: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val before = status(client)
        if (before.on) {
            onLog("· 私有 DNS 本来开着（$HOST）")
            return@withContext true
        }
        if (before.foreign) onLog("· 电视原来设了 ${before.spec}，这次先换成橙龙的，关的时候给你还原回去")

        when (reachable(client, HOST)) {
            false -> {
                onLog("✗ 电视连不上 $HOST（853），私有 DNS 先不开——开了整台电视会没网")
                return@withContext false
            }
            null -> onLog("· 电视上没有 ping 命令，跳过预探测，设完再验一次解析")
            true -> onLog("✓ 电视能连上 $HOST")
        }

        put(client, KEY_MODE, "hostname")
        put(client, KEY_SPEC, HOST)
        delay(1500)

        val after = status(client)
        if (!after.on) {
            onLog("✗ 私有 DNS 没写进去（电视上读回 ${after.mode.ifBlank { "空" }}/${after.spec.ifBlank { "空" }}），已按原样还原")
            restore(client, before)
            return@withContext false
        }
        if (!resolverOk(client)) {
            onLog("✗ 设完域名解析不通，这台电视走不了 DoT，已还原")
            restore(client, before)
            return@withContext false
        }
        onLog("✓ 私有 DNS 已开：$HOST")
        onLog("· 这个开关不改任何应用，关掉就完全恢复；拦不住的原厂桌面推荐位才需要停用组件")
        true
    }

    suspend fun disable(client: AdbClient, onLog: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val before = status(client)
        clear(client, KEY_SPEC)
        put(client, KEY_MODE, "off")
        delay(900)
        val after = status(client)
        if (after.on) {
            onLog("✗ 私有 DNS 没关掉，电视上还是 ${after.spec}")
            return@withContext false
        }
        onLog("✓ 私有 DNS 已关，恢复运营商/路由器分配的 DNS")
        if (before.foreign) onLog("· 电视原来那台 ${before.spec} 没给你恢复，需要的话自己再设一次")
        true
    }

    private suspend fun restore(client: AdbClient, before: State) {
        if (before.spec.isBlank()) clear(client, KEY_SPEC) else put(client, KEY_SPEC, before.spec)
        put(client, KEY_MODE, before.mode.ifBlank { "off" })
    }

    /** 有些固件用私有 DNS 会连带改这个键，关的时候一并清掉。 */
    suspend fun resetExtras(client: AdbClient) {
        withContext(Dispatchers.IO) { clear(client, KEY_HOSTS) }
    }
}
