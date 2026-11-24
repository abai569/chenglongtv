package app.orchard.tv.weather

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import app.orchard.tv.system.DiagLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException
import kotlin.math.roundToInt

enum class WeatherKind { Clear, PartlyCloudy, Cloudy, Fog, Rain, Snow, Thunder }

/** [high] and [low] are today's, shown under the large clock; null in a reading saved by an older version. */
/** One of the next hours, for the hourly weather under the clock: the hour of the day, its reading. */
data class HourWeather(val hour: Int, val celsius: Int, val kind: WeatherKind)

data class WeatherNow(
    val celsius: Int,
    val kind: WeatherKind,
    val day: Boolean,
    val high: Int? = null,
    val low: Int? = null,
    /** The next six hours, oldest first; empty until the request below carries them. */
    val hours: List<HourWeather> = emptyList(),
)

/**
 * The weather beside the home clock, from Open-Meteo: no key, reachable from China. The place is
 * the one the owner names on the phone page, or else a guess from the network's public address.
 * The guess is often wrong behind a proxy (a whole home behind one shows another country), which
 * is why the phone page shows it and lets the owner correct it.
 *
 * The guess comes from ip-api.com, which places Chinese networks by city better than ipinfo.io did
 * (that service put this network in Jiaxing, 300 km from where the TV stands); ipinfo.io is kept
 * as the second choice. ip-api's free endpoint is plain HTTP only, so it is one of the cleartext
 * domains allowed in network_security_config.xml.
 *
 * Fetched when Home comes to the front, at most once an hour; nothing runs while the TV is idle.
 * Compose state, written on the main thread only.
 */
object Weather {
    private const val TAG = "AerialWeather"
    private const val PREFS = "weather"
    private const val REFRESH_MS = 60 * 60 * 1000L
    private const val RETRY_MS = 10 * 60 * 1000L
    private const val RELOCATE_MS = 24 * 60 * 60 * 1000L
    /** A reading older than this is not shown at all. */
    private const val STALE_MS = 3 * 60 * 60 * 1000L
    /** Stands for "no high or low" in the prefs. */
    private const val NONE = Int.MIN_VALUE
    /** 2: the guess came from ip-api.com. 3: ipip.net first. 6: the system's own network location
     *  is asked before the IP services. A guess saved by an older version is thrown away once, so a
     *  place those services put wrong is placed again; a place the owner named is never touched. */
    private const val LOCATION_VERSION = 6
    /** How long the system's network location gets before the IP services are asked instead. */
    private const val SYSTEM_LOCATE_MS = 5_000L

    var now by mutableStateOf<WeatherNow?>(null); private set

    /** Where the weather is for, as a name to show; null until known. */
    var place by mutableStateOf<String?>(null); private set

    /** True when the owner named the place; false while it is guessed from the network. */
    var chosen by mutableStateOf(false); private set

    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false
    private var lastAttempt = 0L
    private var job: Job? = null

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        place = prefs.getString("place", null)
        chosen = prefs.getBoolean("chosen", false)
        if (System.currentTimeMillis() - prefs.getLong("fetched_at", 0) < STALE_MS) {
            val kind = runCatching { WeatherKind.valueOf(prefs.getString("kind", null) ?: "") }.getOrNull()
            if (kind != null) now = WeatherNow(
                prefs.getInt("celsius", 0), kind, prefs.getBoolean("day", true),
                high = prefs.getInt("high", NONE).takeIf { it != NONE },
                low = prefs.getInt("low", NONE).takeIf { it != NONE },
                hours = restoreHours(),
            )
        }
    }

    private fun restoreHours(): List<HourWeather> = runCatching {
        val values = org.json.JSONArray(prefs.getString("hourly_forecast", "[]") ?: "[]")
        (0 until minOf(values.length(), 6)).map { index ->
            val entry = values.getJSONArray(index)
            HourWeather(entry.getInt(0), entry.getInt(1), WeatherKind.valueOf(entry.getString(2)))
        }
    }.getOrDefault(emptyList())

    private var failed = false

    /** Like the daily photos: a failed reading is retried when the network connects (issue #129). */
    fun refreshIfStale(networkCameUp: Boolean = false) {
        if (!started) return
        val since = System.currentTimeMillis() - lastAttempt
        // A guess saved by a location service that got this place wrong is not kept for another
        // day: Home asks for a new one at once. A guess from a coordinate service is never settled
        // either, so a box that could not reach the services that name the town tries again here.
        // A place the owner named himself is never guessed again, whatever the version says.
        val userPlace = chosen || prefs.getString("place_by", null) == "user"
        val relocating = !userPlace && (prefs.getInt("location_version", 1) < LOCATION_VERSION ||
            prefs.getString("place_by", null) == "coords")
        if (relocating || since >= REFRESH_MS || (failed && (networkCameUp || since >= RETRY_MS))) refresh()
    }

    private fun refresh() {
        lastAttempt = System.currentTimeMillis()
        job?.cancel()
        job = scope.launch {
            val reading = withContext(Dispatchers.IO) {
                runCatching { fetch() }.onFailure { Log.w(TAG, "weather unavailable", it) }.getOrNull()
            }
            // The place can have been dropped or renamed on the way (a new guess, or an old one
            // thrown away), so both come back from the prefs, null included.
            place = prefs.getString("place", null)
            chosen = prefs.getBoolean("chosen", false)
            failed = reading == null
            if (reading != null) {
                now = reading
                prefs.edit {
                    putLong("fetched_at", System.currentTimeMillis())
                    putInt("celsius", reading.celsius)
                    putString("kind", reading.kind.name)
                    putBoolean("day", reading.day)
                    putInt("high", reading.high ?: NONE)
                    putInt("low", reading.low ?: NONE)
                    val hourly = org.json.JSONArray()
                    reading.hours.take(6).forEach { hour ->
                        hourly.put(org.json.JSONArray().put(hour.hour).put(hour.celsius).put(hour.kind.name))
                    }
                    putString("hourly_forecast", hourly.toString())
                }
            }
        }
    }

    /** Off the main thread. */
    private fun fetch(): WeatherNow {
        var lat = prefs.getFloat("lat", Float.NaN)
        var lon = prefs.getFloat("lon", Float.NaN)
        val guessedLongAgo = System.currentTimeMillis() - prefs.getLong("located_at", 0) > RELOCATE_MS
        val chosen = prefs.getBoolean("chosen", false)
        if (chosen && !lat.isNaN() && !prefs.getBoolean("checked_against_cities", false)) {
            correctChosenPlace(lat, lon)?.let { lat = it.lat.toFloat(); lon = it.lon.toFloat() }
        }
        // A guess saved by 1.46 or earlier came from ipinfo.io, which put this network in the wrong
        // city. It is dropped once, so the new service places it again; a place the owner named
        // stays as it is. The version is written when a new guess is saved, never before: until
        // then each try still drops the old one rather than keeping a place known to be wrong.
        if (!chosen && prefs.getInt("location_version", 1) < LOCATION_VERSION) {
            prefs.edit { remove("lat"); remove("lon"); remove("place"); remove("located_at") }
            lat = Float.NaN
            lon = Float.NaN
        }

        if (!chosen && (lat.isNaN() || guessedLongAgo || prefs.getString("place_by", null) == "coords")) {
            locate()?.let { lat = it.lat; lon = it.lon }
            // Nothing found yet: no place to ask Open-Meteo about. The reading fails, and the next
            // try is 10 minutes away (RETRY_MS), or at once when the network comes back.
            if (lat.isNaN()) error("no place for the weather yet")
        }
        val json = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&forecast_days=2&timezone=auto"))
        val current = json.getJSONObject("current")
        val daily = json.optJSONObject("daily")
        fun today(key: String) = daily?.optJSONArray(key)?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt()
        return WeatherNow(
            celsius = current.getDouble("temperature_2m").roundToInt(),
            kind = kindOf(current.getInt("weather_code")),
            day = current.optInt("is_day", 1) == 1,
            high = today("temperature_2m_max"),
            low = today("temperature_2m_min"),
            hours = hours(json, current),
        )
    }

    /**
     * The next six hours from the same answer: [json]'s hourly arrays start at midnight of the first
     * day, so the reading starts at the hour the current one is in (today's, then tomorrow's when the
     * evening runs out of them).
     */
    private fun hours(json: JSONObject, current: JSONObject): List<HourWeather> {
        val hourly = json.optJSONObject("hourly") ?: return emptyList()
        val times = hourly.optJSONArray("time") ?: return emptyList()
        val temps = hourly.optJSONArray("temperature_2m") ?: return emptyList()
        val codes = hourly.optJSONArray("weather_code") ?: return emptyList()
        // "2026-10-25T14:00": the hour after the T.
        val nowHour = current.optString("time").substringAfter('T').take(2).toIntOrNull() ?: return emptyList()
        val from = (0 until times.length()).firstOrNull { times.optString(it).substringAfter('T').take(2).toIntOrNull() == nowHour }
            ?: return emptyList()
        return (from until minOf(from + 6, times.length())).mapNotNull { i ->
            val t = temps.optDouble(i).takeIf { !it.isNaN() } ?: return@mapNotNull null
            HourWeather(
                hour = times.optString(i).substringAfter('T').take(2).toIntOrNull() ?: return@mapNotNull null,
                celsius = t.roundToInt(),
                kind = kindOf(codes.optInt(i)),
            )
        }
    }

    /**
     * A place guessed from the network's public address, to ask Open-Meteo about. Saved with the
     * time it was found, so the guess is made again the next day and never pins a moved TV down.
     */
    private class Guess(val lat: Float, val lon: Float, val place: String?)

    /**
     * Guesses the place from the network's public address, in order: ipip.net and ip.zxinc.org,
     * which name Chinese towns (this network: 漯河); then ip-api.com, which put the same address in
     * a Zhengzhou district (ipinfo.io before that put it in Jiaxing, 300 km off); ipinfo.io last.
     * The coordinate services name the city in the TV's language. Null when none of them answers.
     */
    private fun locate(): Guess? {
        val chinese = Locale.getDefault().language == "zh"

        /** The place a service names, looked up in Aerial's own city list for its coordinates. */
        fun named(city: String?): Guess? {
            val name = city?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val found = Cities.find(app, name) ?: return null
            return Guess(found.lat.toFloat(), found.lon.toFloat(), if (chinese) found.name else found.ascii)
        }

        // The system's own network location first: it places this Wi-Fi network within a few
        // kilometres of where the TV stands, while the services below named this address's town
        // 镇江 (their database files the address under another town in Jiangsu). Silent when the
        // permission or the provider is missing, so the IP chain below still answers.
        locateBySystem(chinese)?.let { return it }

        // 太平洋电脑网的库 first, a Chinese one that answers the province and the town for an
        // address: "json": {"ip":"...","pro":"江苏省","city":"苏州市"}. It names towns more finely
        // than myip.ipip.net, which put this household's Jiangsu address in 镇江; that one follows.
        val byPconline = runCatching {
            val text = runCatching { read("http://whois.pconline.com.cn/ipJson.jsp?json=true") }
                .getOrElse { get("https://whois.pconline.com.cn/ipJson.jsp?json=true") }
            val json = JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1))
            val town = json.optString("city").ifBlank { json.optString("pro") }
            named(town) ?: error("pconline named only $town")
        }.onFailure {
            Log.w(TAG, "pconline could not place this network", it)
            DiagLog.i("weather: pconline failed, ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
        // myip.ipip.net second: it named this household's address 漯河, where ip-api put the same
        // address in 管城 (a district of Zhengzhou, 150 km off); 欢喜桌面, the box's own launcher,
        // showed 漯河 from the same network too (it asks its own server, whose database is not
        // free). "当前 IP：223.91.158.74  来自于：中国 河南 漯河  chinamobile.com". Plain HTTP answers
        // the same and is allowed for this host: a host the box cannot reach over HTTPS still gets
        // a chance to answer.
        val byIpip = byPconline ?: runCatching {
            val answer = runCatching { read("http://myip.ipip.net") }.getOrElse { get("https://myip.ipip.net") }
            val words = answer.substringAfter("来自于").trim { it == '：' || it == ':' || it.isWhitespace() }
                .split(' ', '\t', '　').filter { it.isNotBlank() }
            named(words.getOrNull(2)) ?: error("ipip named only ${words.joinToString(" ")}")
        }.onFailure {
            Log.w(TAG, "ipip could not place this network", it)
            DiagLog.i("weather: ipip failed, ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
        // ip.zxinc.org third, a Chinese database that answers for IPv6 addresses as well:
        // "country": "中国\t河南省\t\t漯河市".
        val byName = byIpip ?: runCatching {
            val text = runCatching { read("http://ip.zxinc.org/api.php?type=json") }
                .getOrElse { get("https://ip.zxinc.org/api.php?type=json") }
            val data = JSONObject(text).getJSONObject("data")
            val words = data.optString("country").split('\t', ' ').filter { it.isNotBlank() }
            named(words.lastOrNull()) ?: error("ip.zxinc.org named only ${words.joinToString(" ")}")
        }.onFailure {
            Log.w(TAG, "ip.zxinc.org could not place this network", it)
            DiagLog.i("weather: ip.zxinc.org failed, ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
        // Which of them answered, so a fan's diagnostic log says whose database is wrong.
        val source = when {
            byPconline != null -> "pconline"
            byIpip != null -> "ipip.net"
            byName != null -> "ip.zxinc.org"
            else -> null
        }
        if (byName != null) {
            DiagLog.i("weather: 定位来源=ip（$source），坐标=${byName.lat},${byName.lon}，城市=${byName.place}")
            prefs.edit {
                putFloat("lat", byName.lat)
                putFloat("lon", byName.lon)
                putString("place", byName.place)
                putLong("located_at", System.currentTimeMillis())
                putInt("location_version", LOCATION_VERSION)
                putString("place_by", "names")
            }
            return byName
        }
        val fromIpApi = runCatching {
            // The free endpoint refuses HTTPS ("SSL unavailable for this endpoint"), so this one
            // request is plain HTTP; network_security_config.xml allows it for this host only.
            val ip = JSONObject(get("http://ip-api.com/json/?lang=${if (chinese) "zh-CN" else "en"}"))
            if (ip.optString("status") != "success") error("ip-api: ${ip.optString("message")}")
            Guess(
                ip.getDouble("lat").toFloat(),
                ip.getDouble("lon").toFloat(),
                ip.optString("city").ifBlank { null },
            )
        }.onFailure { Log.w(TAG, "ip-api could not place this network", it) }.getOrNull()
        val guess = fromIpApi ?: runCatching {
            // ipinfo.io: no key, and its "loc" is "lat,lon".
            val ip = JSONObject(get("https://ipinfo.io/json"))
            val loc = ip.getString("loc").split(',')
            val lat = loc[0].toDouble()
            val lon = loc[1].toDouble()
            val city = ip.optString("city").ifBlank { null }
            val name = if (city != null && chinese) {
                Cities.near(app, city, lat, lon, km = 80.0, ascii = true)?.name ?: city
            } else city
            Guess(lat.toFloat(), lon.toFloat(), name)
        }.onFailure { Log.w(TAG, "ipinfo could not place this network", it) }.getOrNull() ?: return null
        prefs.edit {
            putFloat("lat", guess.lat)
            putFloat("lon", guess.lon)
            putString("place", guess.place)
            putLong("located_at", System.currentTimeMillis())
            // A coordinate service's guess is marked as such: location_version stays as it was, so
            // the next refresh asks the services that name the town again rather than keeping a
            // city those services would have placed better.
            putString("place_by", "coords")
        }
        DiagLog.i("weather: 定位来源=ip（坐标库），坐标=${guess.lat},${guess.lon}，城市=${guess.place}")
        return guess
    }

    /**
     * The place from Android's own network location. A TV has no GPS, but NETWORK_PROVIDER places
     * the Wi-Fi network's owner to a kilometre or three, which is the town the IP databases get
     * wrong. Off the main thread only, and only with the location permission already granted (the
     * one that reads the Wi-Fi name; tools/install.sh grants it, nothing is ever prompted); with no
     * permission, no provider, or no fix within [SYSTEM_LOCATE_MS], null and the IP chain answers.
     */
    private fun locateBySystem(chinese: Boolean): Guess? {
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            DiagLog.i("weather: system location not granted, guessing from the address")
            return null
        }
        return runCatching {
            val manager = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: error("no LocationManager")
            val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
                ?: error("no network location provider")
            var point: Location? = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            if (point == null) {
                val latch = CountDownLatch(1)
                val got = AtomicReference<Location?>(null)
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        got.set(location)
                        latch.countDown()
                    }

                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}

                    @Deprecated("Needed on the Android versions the app still runs on")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                }
                // Deprecated on Android 11 but still answered on every version the app runs on;
                // getCurrentLocation would need a main-thread executor and a cancellation signal.
                @Suppress("DEPRECATION")
                runCatching { manager.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
                    .onFailure { error("no fix: ${it.javaClass.simpleName}") }
                latch.await(SYSTEM_LOCATE_MS, TimeUnit.MILLISECONDS)
                @Suppress("DEPRECATION")
                runCatching { manager.removeUpdates(listener) }
                point = got.get()
            }
            val found = point ?: error("no fix from $provider in ${SYSTEM_LOCATE_MS}ms")
            val lat = found.latitude
            val lon = found.longitude
            // The most important listed place within 80 km: a city before a county of the same name.
            val city = Cities.mainNear(app, lat, lon, km = 80.0)
            val guess = Guess(lat.toFloat(), lon.toFloat(), city?.let { if (chinese) it.name else it.ascii })
            prefs.edit {
                putFloat("lat", guess.lat)
                putFloat("lon", guess.lon)
                putString("place", guess.place)
                putLong("located_at", System.currentTimeMillis())
                putInt("location_version", LOCATION_VERSION)
                putString("place_by", "system")
            }
            DiagLog.i("weather: 定位来源=system，坐标=$lat,$lon，城市=${guess.place ?: "80 公里内没有城市"}")
            guess
        }.onFailure {
            Log.w(TAG, "the system could not place this network", it)
            DiagLog.i("weather: system location failed, ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }

    /**
     * A place chosen before 1.29 came from Open-Meteo's geocoder, which took 安庆 for a village in
     * Jiangsu. If a listed city of that name is not where the chosen point is, the city is meant.
     * Checked once.
     */
    private fun correctChosenPlace(lat: Float, lon: Float): Cities.City? {
        val name = prefs.getString("place", null)
        val city = name?.let { runCatching { Cities.find(app, it) }.getOrNull() }
            ?.takeIf { Cities.near(app, it.name, lat.toDouble(), lon.toDouble(), km = 30.0) == null }
        prefs.edit {
            putBoolean("checked_against_cities", true)
            if (city != null) {
                Log.i(TAG, "chosen place $name moved to the city of that name")
                putFloat("lat", city.lat.toFloat()); putFloat("lon", city.lon.toFloat())
            }
        }
        return city
    }

    /**
     * Names the place (from the phone page) and fetches its weather at once. Chinese names are
     * looked up in Aerial's own list first, others (pinyin, places abroad) in Open-Meteo's geocoder.
     * False when there is no such place.
     */
    suspend fun choose(name: String): Boolean {
        val hit = withContext(Dispatchers.IO) {
            runCatching { Cities.find(app, name) }.onFailure { Log.w(TAG, "could not read the city list", it) }.getOrNull()
                ?.let { Triple(it.lat, it.lon, it.name) }
                ?: runCatching {
                    val q = URLEncoder.encode(name.trim(), "UTF-8")
                    val results = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=10&language=zh&format=json"))
                        .optJSONArray("results")
                    val all = (0 until (results?.length() ?: 0)).map { results!!.getJSONObject(it) }
                    // Towns before villages of the same name.
                    val best = all.firstOrNull { it.optString("feature_code").startsWith("PPLA") || it.optString("feature_code") == "PPLC" } ?: all.firstOrNull()
                    best?.let { Triple(it.getDouble("latitude"), it.getDouble("longitude"), it.optString("name").ifBlank { name.trim() }) }
                }.onFailure { Log.w(TAG, "could not look up $name", it) }.getOrNull()
        } ?: return false
        prefs.edit {
            putFloat("lat", hit.first.toFloat())
            putFloat("lon", hit.second.toFloat())
            putString("place", hit.third)
            putBoolean("chosen", true)
            putBoolean("checked_against_cities", true)
            // "user": the owner named it, so no guess ever replaces it, and no version bump does.
            putString("place_by", "user")
            putInt("location_version", LOCATION_VERSION)
        }
        DiagLog.i("weather: 定位来源=user，坐标=${hit.first},${hit.second}，城市=${hit.third}")
        chosen = true
        place = prefs.getString("place", null)
        refresh()
        return true
    }

    /** Back to guessing the place from the network. */
    fun useNetworkLocation() {
        prefs.edit { putBoolean("chosen", false); remove("lat"); remove("lon"); remove("located_at"); remove("place_by") }
        chosen = false
        DiagLog.i("weather: 定位来源=auto，改回自动定位")
        refresh()
    }

    /** WMO weather interpretation codes, as Open-Meteo reports them. */
    private fun kindOf(code: Int): WeatherKind = when (code) {
        0 -> WeatherKind.Clear
        1, 2 -> WeatherKind.PartlyCloudy
        3 -> WeatherKind.Cloudy
        45, 48 -> WeatherKind.Fog
        in 71..77, 85, 86 -> WeatherKind.Snow
        in 95..99 -> WeatherKind.Thunder
        else -> WeatherKind.Rain // drizzle, rain and showers: 51..67, 80..82
    }

    /**
     * Android before 7.1 does not trust the Let's Encrypt root these hosts use; they answer the
     * same over plain HTTP (allowed for them in network_security_config.xml).
     */
    private fun get(url: String): String = try {
        read(url)
    } catch (e: SSLException) {
        read(url.replaceFirst("https://", "http://"))
    }

    private fun read(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 10_000
        return try {
            c.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            c.disconnect()
        }
    }
}
