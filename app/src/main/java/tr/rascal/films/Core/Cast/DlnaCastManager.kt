package tr.rascal.films.Core.Cast

import android.content.Context
import android.net.wifi.WifiManager
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.TimeUnit

@Immutable
data class DlnaDevice(
    val id: String,
    val name: String,
    val host: String,
    val location: String,
    val avTransportUrl: String,
    val renderingControlUrl: String = "",
)

@Immutable
data class DlnaCastState(
    val scanning: Boolean = false,
    val devices: List<DlnaDevice> = emptyList(),
    val activeDevice: DlnaDevice? = null,
    val castingTitle: String = "",
    val isPlaying: Boolean = false,
    val volume: Int = 50,
    val busy: Boolean = false,
    val error: String = "",
    val startOffsetSec: Int = 0,
    val castManifestUrl: String = "",
    val castReferer: String = "",
)

/** Pure-Kotlin SSDP + SOAP DLNA/UPnP MediaRenderer caster (works on Toshiba/Vestel/Samsung/LG Linux TVs). */
class DlnaCastManager(
    context: Context,
    http: OkHttpClient,
) {
    private val appContext = context.applicationContext
    private val soapClient = http.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    private val xmlMediaType = "text/xml; charset=utf-8".toMediaType()

    private val _state = MutableStateFlow(DlnaCastState())
    val State: StateFlow<DlnaCastState> = _state.asStateFlow()

    suspend fun DiscoverDevices(): List<DlnaDevice> = withContext(Dispatchers.IO) {
        _state.update { it.copy(scanning = true, error = "") }
        val found = LinkedHashMap<String, DlnaDevice>()
        var multicastLock: WifiManager.MulticastLock? = null
        var socket: DatagramSocket? = null
        try {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("AnchoFilmsSsdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }

            val targets = listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "urn:schemas-upnp-org:service:AVTransport:1",
            )
            val msearchPayloads = targets.map { st ->
                (
                    "M-SEARCH * HTTP/1.1\r\n" +
                        "HOST: 239.255.255.250:1900\r\n" +
                        "MAN: \"ssdp:discover\"\r\n" +
                        "MX: 2\r\n" +
                        "ST: $st\r\n\r\n"
                    ).toByteArray(Charsets.UTF_8)
            }

            socket = DatagramSocket().apply {
                soTimeout = 700
                reuseAddress = true
            }
            val group = InetAddress.getByName("239.255.255.250")
            repeat(2) {
                for (payload in msearchPayloads) {
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, group, 1900))
                    }
                }
            }

            val buf = ByteArray(4096)
            val locations = LinkedHashMap<String, String>()
            val deadline = System.currentTimeMillis() + 2800L
            while (System.currentTimeMillis() < deadline) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    socket.receive(pkt)
                    val resp = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val locMatch = Regex("(?im)^LOCATION:\\s*(\\S+)").find(resp)
                    val loc = locMatch?.groupValues?.get(1)?.trim() ?: continue
                    val host = pkt.address?.hostAddress.orEmpty()
                    locations.putIfAbsent(loc, host)
                } catch (_: SocketTimeoutException) {
                    // keep waiting until deadline
                }
            }

            for ((loc, host) in locations) {
                val dev = FetchDeviceDescription(loc, host)
                if (dev != null) {
                    found[dev.id] = dev
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            _state.update { it.copy(error = "TV araması başarısız: ${ex.message ?: "ağ hatası"}") }
        } finally {
            runCatching { socket?.close() }
            runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
        }

        val list = found.values.toList().sortedBy { it.name.lowercase() }
        _state.update { it.copy(scanning = false, devices = list) }
        list
    }

    private fun FetchDeviceDescription(locationUrl: String, fallbackHost: String): DlnaDevice? = runCatching {
        val req = Request.Builder().url(locationUrl).get().build()
        soapClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val xml = resp.body?.string() ?: return@runCatching null
            if (!xml.contains("AVTransport", ignoreCase = true)) return@runCatching null

            val friendlyName = Regex("<friendlyName>([^<]+)</friendlyName>", RegexOption.IGNORE_CASE)
                .find(xml)?.groupValues?.get(1)?.trim()
                ?: "Smart TV"
            val udn = Regex("<UDN>([^<]+)</UDN>", RegexOption.IGNORE_CASE)
                .find(xml)?.groupValues?.get(1)?.trim()
                ?: locationUrl

            val avtRaw = Regex("AVTransport[^>]*>.*?<controlURL>([^<]+)</controlURL>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(xml)?.groupValues?.get(1)?.trim()
                ?: return@runCatching null
            val rcRaw = Regex("RenderingControl[^>]*>.*?<controlURL>([^<]+)</controlURL>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(xml)?.groupValues?.get(1)?.trim()

            val base = URL(locationUrl)
            val avtUrl = URL(base, avtRaw).toString()
            val rcUrl = if (!rcRaw.isNullOrBlank()) URL(base, rcRaw).toString() else ""
            val host = base.host.ifBlank { fallbackHost }

            DlnaDevice(
                id = udn,
                name = friendlyName,
                host = host,
                location = locationUrl,
                avTransportUrl = avtUrl,
                renderingControlUrl = rcUrl,
            )
        }
    }.getOrNull()

    suspend fun CastStream(
        device: DlnaDevice,
        streamUrl: String,
        title: String,
        manifestUrl: String,
        referer: String,
        startSec: Int = 0,
    ): Boolean = withContext(Dispatchers.IO) {
        _state.update { it.copy(busy = true, error = "") }
        try {
            // Stop previous media gently (ignore error if idle)
            runCatching {
                SendSoap(
                    url = device.avTransportUrl,
                    serviceType = AV_TRANSPORT,
                    action = "Stop",
                    bodyXml = "<InstanceID>0</InstanceID>",
                )
            }

            val escTitle = EscapeXml(title.ifBlank { "AnchoFilms" })
            val escUrl = EscapeXml(streamUrl)
            val didl = (
                "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
                    "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
                    "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
                    "<item id=\"1\" parentID=\"0\" restricted=\"1\">" +
                    "<dc:title>$escTitle</dc:title>" +
                    "<upnp:class>object.item.videoItem.movie</upnp:class>" +
                    "<res protocolInfo=\"http-get:*:video/mpeg:DLNA.ORG_PN=AVC_TS_NA_ISO;DLNA.ORG_OP=00;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\">$escUrl</res>" +
                    "</item></DIDL-Lite>"
                )
            val setBody = "<InstanceID>0</InstanceID>" +
                "<CurrentURI>$escUrl</CurrentURI>" +
                "<CurrentURIMetaData>${EscapeXml(didl)}</CurrentURIMetaData>"

            val setOk = SendSoap(device.avTransportUrl, AV_TRANSPORT, "SetAVTransportURI", setBody)
            if (!setOk) {
                // Retry once without DIDL metadata (some Linux TVs prefer empty metadata)
                val fallbackSet = "<InstanceID>0</InstanceID><CurrentURI>$escUrl</CurrentURI><CurrentURIMetaData></CurrentURIMetaData>"
                if (!SendSoap(device.avTransportUrl, AV_TRANSPORT, "SetAVTransportURI", fallbackSet)) {
                    _state.update { it.copy(busy = false, error = "${device.name} yayını kabul etmedi.") }
                    return@withContext false
                }
            }

            val playOk = SendSoap(
                url = device.avTransportUrl,
                serviceType = AV_TRANSPORT,
                action = "Play",
                bodyXml = "<InstanceID>0</InstanceID><Speed>1</Speed>",
            )
            if (!playOk) {
                _state.update { it.copy(busy = false, error = "${device.name} oynatma başlatamadı.") }
                return@withContext false
            }

            val vol = if (device.renderingControlUrl.isNotBlank()) FetchVolume(device) else 50
            _state.update {
                it.copy(
                    busy = false,
                    activeDevice = device,
                    castingTitle = title,
                    isPlaying = true,
                    volume = vol,
                    error = "",
                    startOffsetSec = startSec.coerceAtLeast(0),
                    castManifestUrl = manifestUrl,
                    castReferer = referer,
                )
            }
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            _state.update { it.copy(busy = false, error = "TV bağlantısı kurulamadı.") }
            false
        }
    }

    suspend fun TogglePlayPause() = withContext(Dispatchers.IO) {
        val dev = _state.value.activeDevice ?: return@withContext
        val currentlyPlaying = _state.value.isPlaying
        val ok = if (currentlyPlaying) {
            SendSoap(dev.avTransportUrl, AV_TRANSPORT, "Pause", "<InstanceID>0</InstanceID>")
        } else {
            SendSoap(dev.avTransportUrl, AV_TRANSPORT, "Play", "<InstanceID>0</InstanceID><Speed>1</Speed>")
        }
        if (ok) _state.update { it.copy(isPlaying = !currentlyPlaying) }
    }

    suspend fun StopCasting() = withContext(Dispatchers.IO) {
        val dev = _state.value.activeDevice ?: return@withContext
        runCatching { SendSoap(dev.avTransportUrl, AV_TRANSPORT, "Stop", "<InstanceID>0</InstanceID>") }
        _state.update {
            it.copy(
                activeDevice = null,
                castingTitle = "",
                isPlaying = false,
                error = "",
                startOffsetSec = 0,
            )
        }
    }

    suspend fun AdjustVolume(delta: Int) = withContext(Dispatchers.IO) {
        val dev = _state.value.activeDevice ?: return@withContext
        if (dev.renderingControlUrl.isBlank()) return@withContext
        val next = (_state.value.volume + delta).coerceIn(0, 100)
        val ok = SendSoap(
            url = dev.renderingControlUrl,
            serviceType = RENDERING_CONTROL,
            action = "SetVolume",
            bodyXml = "<InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>$next</DesiredVolume>",
        )
        if (ok) _state.update { it.copy(volume = next) }
    }

    private fun FetchVolume(device: DlnaDevice): Int = runCatching {
        val resp = SendSoapWithResponse(
            url = device.renderingControlUrl,
            serviceType = RENDERING_CONTROL,
            action = "GetVolume",
            bodyXml = "<InstanceID>0</InstanceID><Channel>Master</Channel>",
        ) ?: return@runCatching 50
        Regex("<CurrentVolume>(\\d+)</CurrentVolume>", RegexOption.IGNORE_CASE)
            .find(resp)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100) ?: 50
    }.getOrDefault(50)

    private fun SendSoap(url: String, serviceType: String, action: String, bodyXml: String): Boolean =
        SendSoapWithResponse(url, serviceType, action, bodyXml) != null

    private fun SendSoapWithResponse(url: String, serviceType: String, action: String, bodyXml: String): String? {
        val envelope =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
                "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
                "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
                "<s:Body><u:$action xmlns:u=\"$serviceType\">$bodyXml</u:$action></s:Body>" +
                "</s:Envelope>"
        val req = Request.Builder()
            .url(url)
            .post(envelope.toRequestBody(xmlMediaType))
            .header("SOAPACTION", "\"$serviceType#$action\"")
            .build()
        return soapClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string().orEmpty()
        }
    }

    private fun EscapeXml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    companion object {
        private const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
        private const val RENDERING_CONTROL = "urn:schemas-upnp-org:service:RenderingControl:1"
    }
}
