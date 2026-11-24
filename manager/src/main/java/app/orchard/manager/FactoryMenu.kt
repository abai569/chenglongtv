package app.orchard.manager

import android.util.Xml
import java.io.StringReader
import kotlinx.coroutines.delay
import org.xmlpull.v1.XmlPullParser

/** Opens a detected TCL factory Activity without writing any factory settings. */
internal object FactoryMenu {
    suspend fun open(client: AdbClient?, log: (String) -> Unit) {
        if (client == null) {
            log("请先连接电视，再打开工厂模式。")
            return
        }
        try {
            openDetected(client, log)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            val detail = error.message ?: error.javaClass.simpleName
            log("工厂模式详细原因：$detail")
            val message = when {
                Regex("Permission Denial|SecurityException|permission denied|not exported", RegexOption.IGNORE_CASE).containsMatchIn(detail) ->
                    "电视系统限制了工厂菜单启动，本次打开失败。"
                Regex("timeout|timed out|超时|closed|reset|offline|broken pipe|EOF|断开|断连|socket", RegexOption.IGNORE_CASE).containsMatchIn(detail) ->
                    "连接中断或电视响应超时，请检查连接后重试。"
                else -> "打开工厂模式失败：$detail"
            }
            log(message)
        }
    }

    private suspend fun openDetected(client: AdbClient, log: (String) -> Unit) {
        val pkg = "com.tcl.factory.view"
        log("正在识别 TCL 工厂菜单…")
        val packagePath = client.shell("pm path $pkg", AdbClient.PROBE_TIMEOUT_MS)
        log("工厂菜单检测结果：${packagePath.trim().ifBlank { "未返回安装路径" }.take(500)}")
        if (!packagePath.lineSequence().any { it.trim().startsWith("package:") }) {
            if (packagePath.contains("Exception", ignoreCase = true) || packagePath.contains("Error:", ignoreCase = true)) {
                error(packagePath.trim())
            }
            log("这台电视未检测到支持的 TCL 工厂菜单，当前固件暂不支持此入口。")
            return
        }
        val dump = client.shell("dumpsys package $pkg", AdbClient.PROBE_TIMEOUT_MS)
        val preferred = "$pkg/.MainMenu"
        val resolved = client.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $pkg", AdbClient.PROBE_TIMEOUT_MS)
        val candidates = buildList {
            if (dump.contains("$pkg.MainMenu") || dump.contains(preferred)) add(preferred)
            Regex("""com\.tcl\.factory\.view/[A-Za-z0-9_.$]+""").findAll(resolved).forEach { add(it.value) }
        }.distinct()
        if (candidates.isEmpty()) {
            log("工厂菜单入口检测详情：${resolved.trim().take(500)}")
            log("电视已安装工厂菜单，但当前固件的启动入口尚未适配。")
            return
        }
        var failure = ""
        for (component in candidates) {
            log("正在关闭旧工厂菜单并重新打开首页…")
            val stopped = client.shell("am force-stop $pkg 2>&1 && echo FACTORY_STOP_OK", AdbClient.PROBE_TIMEOUT_MS)
            check(stopped.lineSequence().any { it.trim() == "FACTORY_STOP_OK" }) {
                "关闭旧工厂菜单失败：${stopped.trim().take(500)}"
            }
            val result = client.shell("am start -W -n $component", 15_000)
            log("工厂菜单启动结果：${result.trim().take(500)}")
            if (Regex("Error|Exception|Permission Denial", RegexOption.IGNORE_CASE).containsMatchIn(result)) {
                failure = result.trim(); continue
            }
            repeat(4) {
                val foreground = client.shell("dumpsys activity activities", AdbClient.PROBE_TIMEOUT_MS)
                    .lineSequence().filter { it.contains("mResumedActivity") || it.contains("topResumedActivity") }.joinToString("\n")
                val activity = component.substringAfter('/').let { if (it.startsWith('.')) pkg + it else it }
                if (foreground.contains(component) || foreground.contains("$pkg/$activity")) {
                    if (!isMainMenuVisible(client, pkg)) {
                        log("工厂菜单已启动，请查看电视画面；当前机型的首页识别尚未适配。")
                        return
                    }
                    log("工厂菜单已重新打开：$component（主菜单首页已确认）")
                    return
                }
                delay(250)
            }
            failure = "启动请求已发送，但前台未确认 $component"
        }
        error("打开工厂模式失败：$failure")
    }

    private fun isMainMenuVisible(client: AdbClient, pkg: String): Boolean {
        val path = "/data/local/tmp/orchard_factory_${java.util.UUID.randomUUID()}.xml"
        val xml = try {
            client.shell("uiautomator dump $path >/dev/null 2>&1 && cat $path", 15_000)
        } finally {
            runCatching { client.shell("rm -f $path", AdbClient.PROBE_TIMEOUT_MS) }
        }
        val start = xml.indexOf("<hierarchy")
        if (start < 0) return false
        return runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xml.substring(start)))
            var mainMenu = false
            var hotelMenu = false
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "node") {
                    val id = parser.getAttributeValue(null, "resource-id")
                    val text = parser.getAttributeValue(null, "text").orEmpty()
                    if (id == "$pkg:id/path" && text.trim().trimEnd('\\') == "Main menu") {
                        mainMenu = true
                    }
                    if (id == "$pkg:id/label" && text == "Hotel menu") hotelMenu = true
                }
                parser.next()
            }
            mainMenu && hotelMenu
        }.getOrDefault(false)
    }
}
