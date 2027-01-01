package tr.rascal.films.Core.Stream

import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.net.Socket
import java.net.SocketException
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToLong

class LocalStreamProxyServer(
    http: OkHttpClient,
    private val refererRegistry: RefererRegistry
) {

    private val proxyClient: OkHttpClient = http.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val lifecycleLock = Any()
    private val running = AtomicBoolean(false)

    @Volatile
    private var boundPort: Int = 0

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var executor: ExecutorService? = null

    @Volatile
    private var acceptThread: Thread? = null

    fun Start(): Int = synchronized(lifecycleLock) {
        if (IsRunning()) {
            return boundPort
        }
        StopInternal()

        val socket = ServerSocket(0, SocketBacklog, InetAddress.getByName("0.0.0.0"))
        val workerCounter = AtomicInteger(1)
        val pool = Executors.newFixedThreadPool(WorkerPoolSize) { runnable ->
            Thread(runnable, "StreamProxyWorker-${workerCounter.getAndIncrement()}").apply {
                isDaemon = true
            }
        }

        serverSocket = socket
        executor = pool
        boundPort = socket.localPort
        running.set(true)

        val thread = Thread({ AcceptLoop(socket, pool) }, "StreamProxyAcceptor").apply {
            isDaemon = true
            start()
        }
        acceptThread = thread
        return boundPort
    }

    fun Stop() = synchronized(lifecycleLock) {
        StopInternal()
    }

    fun IsRunning(): Boolean {
        return running.get() && serverSocket?.isClosed == false && boundPort > 0
    }

    fun GetPort(): Int = boundPort

    fun BuildManifestUrl(upstreamUrl: String, referer: String = ""): String {
        return BuildEndpointUrl("/manifest", upstreamUrl, referer)
    }

    fun BuildChunkUrl(upstreamUrl: String, referer: String = ""): String {
        return BuildEndpointUrl("/chunk", upstreamUrl, referer)
    }

    fun BuildSubtitleUrl(upstreamUrl: String, referer: String = ""): String {
        return BuildEndpointUrl("/subtitle", upstreamUrl, referer)
    }

    /** Returns phone's active Wi-Fi/LAN IPv4 address so Smart TVs on the same network can pull media. */
    fun GetPhoneLanIp(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return LoopbackHost
            var fallback: String? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith("192.168.")) return ip
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback ?: LoopbackHost
        } catch (_: Exception) {
            LoopbackHost
        }
    }

    /** Builds a continuous live MPEG-TS URL (video/mpeg) compatible with Toshiba/Vestel/Samsung/LG DLNA TVs. */
    fun BuildDlnaStreamUrl(manifestUrl: String, referer: String = "", startSec: Int = 0): String {
        val port = Start()
        val lanIp = GetPhoneLanIp()
        val encUrl = EncodeBase64Url(manifestUrl)
        val sb = StringBuilder("http://$lanIp:$port/dlna/stream.ts?u=$encUrl")
        if (referer.isNotBlank()) {
            sb.append("&r=").append(EncodeBase64Url(referer))
        }
        if (startSec > 0) {
            sb.append("&start=").append(startSec)
        }
        return sb.toString()
    }

    private fun StopInternal() {
        running.set(false)
        val socket = serverSocket
        serverSocket = null
        boundPort = 0

        if (socket != null) {
            try {
                socket.close()
            } catch (_: IOException) {
                // Ignore close errors
            }
        }

        val thread = acceptThread
        acceptThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            thread.interrupt()
        }

        val pool = executor
        executor = null
        if (pool != null) {
            pool.shutdownNow()
        }
    }

    private fun BuildEndpointUrl(path: String, upstreamUrl: String, referer: String): String {
        val currentPort = boundPort
        val encodedUrl = EncodeBase64Url(upstreamUrl)
        val cleanReferer = referer.trim()
        return if (cleanReferer.isNotEmpty()) {
            val encodedRef = EncodeBase64Url(cleanReferer)
            "http://$LoopbackHost:$currentPort$path?u=$encodedUrl&r=$encodedRef"
        } else {
            "http://$LoopbackHost:$currentPort$path?u=$encodedUrl"
        }
    }

    private fun AcceptLoop(socket: ServerSocket, pool: ExecutorService) {
        while (running.get() && !socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (!running.get() || socket.isClosed) break
                continue
            }

            try {
                pool.execute { HandleClient(client) }
            } catch (_: Exception) {
                CloseQuietly(client)
            }
        }
    }

    private fun HandleClient(socket: Socket) {
        try {
            socket.soTimeout = ClientSocketTimeoutMs
            socket.tcpNoDelay = true

            val input = BufferedInputStream(socket.getInputStream(), 8 * 1024)
            val output = socket.getOutputStream()

            val request = ParseHttpRequest(input) ?: run {
                WriteJsonError(output, 400, "Bad request", isHead = false)
                return
            }

            if (request.method == "OPTIONS") {
                WriteOptionsResponse(output)
                return
            }

            val isHead = request.method == "HEAD"
            if (request.method != "GET" && !isHead) {
                WriteJsonError(output, 405, "Method not allowed", isHead)
                return
            }

            val upstreamUrl = request.queryParams["u"]?.let { DecodeBase64Url(it) }?.trim().orEmpty()
            val explicitReferer = request.queryParams["r"]?.let { DecodeBase64Url(it) }?.trim().orEmpty()

            if (!IsValidHttpUrl(upstreamUrl)) {
                WriteJsonError(output, 400, "Invalid upstream url", isHead)
                return
            }

            val startSec = request.queryParams["start"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            when (request.path) {
                "/manifest" -> HandleManifest(upstreamUrl, explicitReferer, isHead, output)
                "/chunk" -> HandleChunk(upstreamUrl, explicitReferer, request.headers["range"], isHead, output)
                "/subtitle" -> HandleSubtitle(upstreamUrl, explicitReferer, isHead, output)
                "/dlna/stream.ts" -> HandleDlnaStreamTs(upstreamUrl, explicitReferer, startSec, isHead, output)
                else -> WriteJsonError(output, 404, "Not found", isHead)
            }
        } catch (_: SocketException) {
            // Broken pipe / client reset — ignore silently
        } catch (_: IOException) {
            // Client disconnected or upstream read reset — ignore silently
        } catch (_: Exception) {
            // Guard worker thread from crashing pool
        } finally {
            CloseQuietly(socket)
        }
    }

    private data class DlnaSegment(
        val url: String,
        val durationSec: Double,
        val keyUrl: String? = null,
        val keyIvHex: String? = null,
        val seq: Long = 0L,
    )

    /**
     * Streams HLS .ts segments back-to-back as a single continuous `video/mpeg` HTTP stream
     * so Linux Smart TVs without HLS/m3u8 support (e.g. Toshiba/Vestel DLNA) play movies directly.
     */
    private fun HandleDlnaStreamTs(
        manifestUrl: String,
        explicitReferer: String,
        startSec: Int,
        isHead: Boolean,
        output: OutputStream,
    ) {
        val dlnaHeaders = (
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: video/mpeg\r\n" +
                "Accept-Ranges: none\r\n" +
                "Cache-Control: no-cache, no-store\r\n" +
                "Connection: close\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "transferMode.dlna.org: Streaming\r\n" +
                "contentFeatures.dlna.org: DLNA.ORG_PN=AVC_TS_NA_ISO;DLNA.ORG_OP=00;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n" +
                "\r\n"
            ).toByteArray(Charsets.US_ASCII)

        if (isHead) {
            output.write(dlnaHeaders)
            output.flush()
            return
        }

        // 1. Fetch master (or media) playlist
        val initialText = FetchManifestText(manifestUrl, explicitReferer) ?: run {
            WriteJsonError(output, 502, "Manifest unavailable", isHead = false)
            return
        }

        var mediaUrl = manifestUrl
        var mediaText = initialText.first
        var activeRef = initialText.second

        if (mediaText.contains("#EXT-X-STREAM-INF:", ignoreCase = true)) {
            val chosen = PickBestVariantUrl(manifestUrl, mediaText)
            if (chosen != null) {
                val sub = FetchManifestText(chosen, activeRef)
                if (sub != null) {
                    mediaUrl = chosen
                    mediaText = sub.first
                    activeRef = sub.second
                }
            }
        }

        // 2. Parse segments (handling optional AES-128 key)
        val segments = ParseMediaSegments(mediaUrl, mediaText)
        if (segments.isEmpty()) {
            WriteJsonError(output, 502, "No segments found", isHead = false)
            return
        }

        // 3. Skip segments before startSec for smooth resume
        var cumulative = 0.0
        var startIdx = 0
        if (startSec > 0) {
            for (i in segments.indices) {
                if (cumulative + segments[i].durationSec >= startSec) {
                    startIdx = i
                    break
                }
                cumulative += segments[i].durationSec
            }
        }

        output.write(dlnaHeaders)
        output.flush()

        val keyCache = HashMap<String, ByteArray>()
        val buf = ByteArray(32 * 1024)

        for (i in startIdx until segments.size) {
            if (!running.get()) break
            val seg = segments[i]
            val fetched = FetchUpstreamWithReferer(seg.url, activeRef, range = null) ?: break
            val (segRes, usedRef) = fetched
            activeRef = usedRef
            segRes.use { res ->
                if (!res.isSuccessful) return
                val body = res.body ?: return
                if (seg.keyUrl != null) {
                    val keyBytes = keyCache.getOrPut(seg.keyUrl) {
                        FetchRawBytes(seg.keyUrl, activeRef) ?: return
                    }
                    val encryptedBytes = body.bytes()
                    val ivBytes = BuildAesIv(seg.keyIvHex, seg.seq)
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
                    val plain = cipher.doFinal(encryptedBytes)
                    output.write(plain)
                    output.flush()
                } else {
                    val input = body.byteStream()
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            }
        }
    }

    private fun FetchManifestText(url: String, referer: String): Pair<String, String>? {
        val fetched = FetchUpstreamWithReferer(url, referer, range = null) ?: return null
        val (res, usedRef) = fetched
        res.use { r ->
            if (!r.isSuccessful) return null
            val body = r.body ?: return null
            val raw = ReadBoundedBytes(body, MaxManifestBytes) ?: return null
            val txt = String(raw, Charsets.UTF_8).removePrefix("\uFEFF")
            if (!txt.trimStart().startsWith("#EXTM3U")) return null
            return txt to usedRef
        }
    }

    private fun FetchRawBytes(url: String, referer: String): ByteArray? {
        val fetched = FetchUpstreamWithReferer(url, referer, range = null) ?: return null
        fetched.first.use { r ->
            if (!r.isSuccessful) return null
            return r.body?.bytes()
        }
    }

    private fun PickBestVariantUrl(masterUrl: String, masterText: String): String? {
        val baseDir = BuildBaseDirUrl(masterUrl)
        val lines = masterText.split(LineSplitRegex)
        var bestUrl: String? = null
        var bestScore = -1
        var pendingScore = -1
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                val resMatch = ResolutionRegex.find(line)
                val height = resMatch?.groupValues?.get(2)?.toIntOrNull() ?: 720
                // Prefer 1080p (score 1080) > 720p > 480p; cap <= 1080p for TV decoder safety
                pendingScore = if (height in 1..1080) height else 500
            } else if (pendingScore >= 0 && line.isNotEmpty() && !line.startsWith("#")) {
                val abs = ResolveRelativeUrl(line, baseDir)
                if (pendingScore > bestScore && abs.isNotBlank()) {
                    bestScore = pendingScore
                    bestUrl = abs
                }
                pendingScore = -1
            }
        }
        return bestUrl
    }

    private fun ParseMediaSegments(mediaUrl: String, mediaText: String): List<DlnaSegment> {
        val baseDir = BuildBaseDirUrl(mediaUrl)
        val lines = mediaText.split(LineSplitRegex)
        val out = ArrayList<DlnaSegment>()
        var seq = 0L
        var curDur = 0.0
        var curKeyUrl: String? = null
        var curKeyIv: String? = null
        for (raw in lines) {
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    seq = line.substringAfter(":").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    if (line.contains("METHOD=NONE", ignoreCase = true)) {
                        curKeyUrl = null
                        curKeyIv = null
                    } else if (line.contains("METHOD=AES-128", ignoreCase = true)) {
                        val u = UriAttributeRegex.find(line)?.groupValues?.get(1)
                        curKeyUrl = u?.let { ResolveRelativeUrl(it, baseDir) }
                        curKeyIv = Regex("""IV=0x([0-9a-fA-F]+)""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)
                    }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    curDur = line.substringAfter(":").substringBefore(",").trim().toDoubleOrNull() ?: 6.0
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val abs = ResolveRelativeUrl(line, baseDir)
                    if (abs.isNotBlank()) {
                        out.add(DlnaSegment(abs, curDur, curKeyUrl, curKeyIv, seq))
                        seq++
                    }
                    curDur = 0.0
                }
            }
        }
        return out
    }

    private fun ResolveRelativeUrl(raw: String, baseDir: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        return try {
            when {
                clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> clean
                clean.startsWith("//") -> "https:$clean"
                else -> URL(URL(baseDir), clean).toString()
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun BuildAesIv(hexIv: String?, seq: Long): ByteArray {
        val iv = ByteArray(16)
        if (!hexIv.isNullOrBlank()) {
            val padded = hexIv.padStart(32, '0').takeLast(32)
            for (i in 0 until 16) {
                iv[i] = padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } else {
            var v = seq
            for (i in 15 downTo 8) {
                iv[i] = (v and 0xFF).toByte()
                v = v shr 8
            }
        }
        return iv
    }

    private fun HandleManifest(
        manifestUrl: String,
        explicitReferer: String,
        isHead: Boolean,
        output: OutputStream
    ) {
        val fetchResult = FetchUpstreamWithReferer(manifestUrl, explicitReferer, range = null)
        if (fetchResult == null) {
            WriteJsonError(output, 502, "Manifest unavailable", isHead)
            return
        }

        val (response, effectiveReferer) = fetchResult
        response.use { res ->
            if (!res.isSuccessful) {
                WriteJsonError(output, ClampErrorStatus(res.code), "Manifest unavailable", isHead)
                return
            }

            val body = res.body
            if (body == null) {
                WriteJsonError(output, 502, "Empty manifest", isHead)
                return
            }

            val rawBytes = ReadBoundedBytes(body, MaxManifestBytes)
            if (rawBytes == null) {
                WriteJsonError(output, 502, "Manifest too large", isHead)
                return
            }

            val content = String(rawBytes, Charsets.UTF_8).removePrefix("\uFEFF")
            if (!content.trimStart().startsWith("#EXTM3U")) {
                WriteJsonError(output, 502, "Invalid manifest", isHead)
                return
            }

            val baseDirUrl = BuildBaseDirUrl(manifestUrl)
            val lines = NormalizeMasterBandwidths(content.split(LineSplitRegex))
            var expectVariantUri = false

            val rewrittenLines = ArrayList<String>(lines.size)
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) {
                    rewrittenLines.add(line)
                    continue
                }

                if (trimmed.startsWith("#EXT-X-")) {
                    if (trimmed.startsWith("#EXT-X-STREAM-INF:")) {
                        expectVariantUri = true
                    }
                    if (trimmed.contains("URI=\"")) {
                        val isKeyLine = trimmed.startsWith("#EXT-X-KEY:") || trimmed.startsWith("#EXT-X-SESSION-KEY:")
                        val isMapLine = trimmed.startsWith("#EXT-X-MAP:")
                        val replaced = UriAttributeRegex.replace(trimmed) { match ->
                            val uriValue = match.groupValues[1]
                            val absolute = ResolveUrl(baseDirUrl, uriValue)
                            refererRegistry.Put(absolute, effectiveReferer)
                            val proxied = when {
                                isKeyLine || isMapLine -> BuildChunkUrl(absolute, effectiveReferer)
                                else -> BuildManifestUrl(absolute, effectiveReferer)
                            }
                            "URI=\"$proxied\""
                        }
                        rewrittenLines.add(replaced)
                    } else {
                        rewrittenLines.add(line)
                    }
                    continue
                }

                if (trimmed.startsWith("#")) {
                    rewrittenLines.add(line)
                    continue
                }

                val absolute = ResolveUrl(baseDirUrl, trimmed)
                refererRegistry.Put(absolute, effectiveReferer)

                val pathnameLower = ExtractPathnameLower(absolute, trimmed)
                val hasMediaExt = MediaExtRegex.containsMatchIn(pathnameLower)
                val isVtt = pathnameLower.endsWith(".vtt")
                val isSubManifest = expectVariantUri ||
                    pathnameLower.endsWith(".m3u8") ||
                    (!hasMediaExt && !isVtt && (pathnameLower.contains("/opl/") || pathnameLower.contains("/oget/")))

                expectVariantUri = false

                val proxiedUri = when {
                    isSubManifest -> BuildManifestUrl(absolute, effectiveReferer)
                    isVtt -> BuildSubtitleUrl(absolute, effectiveReferer)
                    else -> BuildChunkUrl(absolute, effectiveReferer)
                }
                rewrittenLines.add(proxiedUri)
            }

            val payload = rewrittenLines.joinToString("\n").toByteArray(Charsets.UTF_8)
            val headers = linkedMapOf(
                "Content-Type" to "application/vnd.apple.mpegurl",
                "Content-Length" to payload.size.toString(),
                "Cache-Control" to "no-cache",
                "X-Content-Type-Options" to "nosniff",
                "Access-Control-Allow-Origin" to "*",
                "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
                "Access-Control-Allow-Headers" to "Range, Content-Type, Authorization",
                "Connection" to "close"
            )
            WriteHttpHead(output, 200, "OK", headers)
            if (!isHead) {
                output.write(payload)
            }
            output.flush()
        }
    }

    private fun HandleChunk(
        segmentUrl: String,
        explicitReferer: String,
        clientRange: String?,
        isHead: Boolean,
        output: OutputStream
    ) {
        val isKey = InferMediaExt(segmentUrl, "") == "key"
        val range = if (!isKey && !clientRange.isNullOrBlank()) clientRange else null

        val fetchResult = FetchUpstreamWithReferer(segmentUrl, explicitReferer, range)
        if (fetchResult == null) {
            WriteJsonError(output, 502, "Video chunk unavailable", isHead)
            return
        }

        val (response, _) = fetchResult
        response.use { res ->
            val status = res.code
            if (status !in 200..299) {
                WriteJsonError(output, ClampErrorStatus(status), "Video chunk unavailable", isHead)
                return
            }

            val contentType = InferMediaContentType(segmentUrl, res.header("Content-Type"), isKey)
            val headers = linkedMapOf(
                "Content-Type" to contentType,
                "Accept-Ranges" to (SanitizeHeaderValue(res.header("Accept-Ranges")) ?: "bytes"),
                "Cache-Control" to "public, max-age=31536000, immutable",
                "X-Content-Type-Options" to "nosniff",
                "Access-Control-Allow-Origin" to "*",
                "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
                "Access-Control-Allow-Headers" to "Range, Content-Type, Authorization",
                "Connection" to "close"
            )

            val contentLength = SanitizeHeaderValue(res.header("Content-Length"))
            if (!contentLength.isNullOrEmpty()) {
                headers["Content-Length"] = contentLength
            }
            val contentRange = SanitizeHeaderValue(res.header("Content-Range"))
            if (!contentRange.isNullOrEmpty()) {
                headers["Content-Range"] = contentRange
            }

            WriteHttpHead(output, status, StatusReason(status), headers)
            output.flush()

            if (isHead) return

            val body = res.body ?: return
            val buffer = ByteArray(StreamBufferSize)
            body.byteStream().use { upstreamStream ->
                while (running.get()) {
                    val read = upstreamStream.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
    }

    private fun HandleSubtitle(
        subtitleUrl: String,
        explicitReferer: String,
        isHead: Boolean,
        output: OutputStream
    ) {
        val fetchResult = FetchUpstreamWithReferer(subtitleUrl, explicitReferer, range = null)
        if (fetchResult == null) {
            WriteJsonError(output, 502, "Subtitle unavailable", isHead)
            return
        }

        val (response, _) = fetchResult
        response.use { res ->
            if (!res.isSuccessful) {
                WriteJsonError(output, ClampErrorStatus(res.code), "Subtitle unavailable", isHead)
                return
            }

            val body = res.body
            if (body == null) {
                WriteJsonError(output, 502, "Subtitle empty", isHead)
                return
            }

            val rawBytes = ReadBoundedBytes(body, MaxSubtitleBytes)
            if (rawBytes == null) {
                WriteJsonError(output, 502, "Subtitle too large", isHead)
                return
            }

            val vttText = DecodeSubtitleBytes(rawBytes)
            val payload = vttText.toByteArray(Charsets.UTF_8)

            val headers = linkedMapOf(
                "Content-Type" to "text/vtt; charset=utf-8",
                "Content-Length" to payload.size.toString(),
                "Cache-Control" to "public, max-age=86400",
                "X-Content-Type-Options" to "nosniff",
                "Access-Control-Allow-Origin" to "*",
                "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
                "Access-Control-Allow-Headers" to "Range, Content-Type, Authorization",
                "Connection" to "close"
            )
            WriteHttpHead(output, 200, "OK", headers)
            if (!isHead) {
                output.write(payload)
            }
            output.flush()
        }
    }

    private fun FetchUpstreamWithReferer(
        url: String,
        explicitReferer: String,
        range: String?
    ): Pair<Response, String>? {
        val primaryReferer = if (explicitReferer.isNotEmpty()) {
            refererRegistry.Put(url, explicitReferer)
            explicitReferer
        } else {
            refererRegistry.GetOrOrigin(url)
        }

        val firstResponse = ExecuteUpstreamRequest(url, primaryReferer, range) ?: return null
        if (firstResponse.code == 401 || firstResponse.code == 403) {
            val alternateReferer = refererRegistry.GetAlternateReferer(url, primaryReferer)
            if (alternateReferer.isNotEmpty()) {
                firstResponse.close()
                val retryResponse = ExecuteUpstreamRequest(url, alternateReferer, range) ?: return null
                if (retryResponse.isSuccessful) {
                    refererRegistry.Put(url, alternateReferer)
                }
                return Pair(retryResponse, alternateReferer)
            }
        }
        return Pair(firstResponse, primaryReferer)
    }

    private fun ExecuteUpstreamRequest(url: String, referer: String, range: String?): Response? {
        return try {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", StreamHeaders.UserAgent)
                .header("Accept", StreamHeaders.AcceptAny)
                .header("Accept-Encoding", StreamHeaders.AcceptEncodingIdentity)
                .get()

            if (referer.isNotEmpty()) {
                builder.header("Referer", referer)
            }
            if (!range.isNullOrBlank()) {
                builder.header("Range", range)
            }

            proxyClient.newCall(builder.build()).execute()
        } catch (_: Exception) {
            null
        }
    }

    internal fun NormalizeMasterBandwidths(lines: List<String>): List<String> {
        val lowerBandwidths = ArrayList<Long>()
        for (raw in lines) {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("#EXT-X-STREAM-INF:")) continue
            val bw = BandwidthRegex.find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: continue
            val resMatch = ResolutionRegex.find(trimmed) ?: continue
            val w = resMatch.groupValues[1].toIntOrNull() ?: continue
            val h = resMatch.groupValues[2].toIntOrNull() ?: continue
            if (bw in 1L..4_999_999L && w < 1600 && h < 900) {
                lowerBandwidths.add(bw)
            }
        }

        if (lowerBandwidths.isEmpty()) return lines

        val refMaxLower = lowerBandwidths.max()
        val normalized1080 = (refMaxLower * 2.2)
            .coerceIn(2_000_000.0, 6_000_000.0)
            .roundToLong()

        return lines.map { raw ->
            val trimmed = raw.trim()
            if (!trimmed.startsWith("#EXT-X-STREAM-INF:")) return@map raw
            val bw = BandwidthRegex.find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: return@map raw
            val resMatch = ResolutionRegex.find(trimmed) ?: return@map raw
            val w = resMatch.groupValues[1].toIntOrNull() ?: return@map raw
            val h = resMatch.groupValues[2].toIntOrNull() ?: return@map raw
            if (w <= 1920 && h <= 1200 && bw > 15_000_000L && bw > refMaxLower * 6L) {
                BandwidthRegex.replaceFirst(raw, "BANDWIDTH=$normalized1080")
            } else {
                raw
            }
        }
    }

    internal fun DecodeSubtitleBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "WEBVTT\n\n"
        var text = String(bytes, Charsets.UTF_8)
        if (text.contains('\uFFFD')) {
            text = try {
                String(bytes, Windows1254Charset)
            } catch (_: Exception) {
                text
            }
        }
        text = text.removePrefix("\uFEFF")
        text = SrtTimestampRegex.replace(text) { match ->
            "${match.groupValues[1]}.${match.groupValues[2]}${match.groupValues[3]}.${match.groupValues[4]}"
        }
        if (!text.trimStart().startsWith("WEBVTT")) {
            text = "WEBVTT\n\n$text"
        }
        return text
    }

    private fun InferMediaExt(urlStr: String, fallback: String): String {
        return try {
            val pathname = URL(urlStr).path.lowercase()
            val match = InferExtRegex.find(pathname)
            match?.groupValues?.get(1)?.lowercase() ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun InferMediaContentType(urlStr: String, upstreamType: String?, isKey: Boolean): String {
        if (isKey) return "application/octet-stream"
        val ext = InferMediaExt(urlStr, "")
        when (ext) {
            "m4s" -> return "video/iso.segment"
            "mp4", "m4v" -> return "video/mp4"
            "m4a", "aac" -> return "audio/aac"
            "vtt" -> return "text/vtt; charset=utf-8"
            "key" -> return "application/octet-stream"
            "ts" -> return "video/mp2t"
        }
        if (!upstreamType.isNullOrBlank()) {
            val lower = upstreamType.lowercase().substringBefore(';').trim()
            if (lower.startsWith("video/") || lower.startsWith("audio/") || lower == "application/octet-stream") {
                return lower
            }
        }
        return "video/mp2t"
    }

    private fun BuildBaseDirUrl(manifestUrl: String): String {
        val parsed = URL(manifestUrl)
        val portPart = if (parsed.port != -1 && parsed.port != parsed.defaultPort) {
            ":${parsed.port}"
        } else {
            ""
        }
        val path = parsed.path.ifEmpty { "/" }
        val lastSlash = path.lastIndexOf('/')
        val basePath = if (lastSlash >= 0) path.substring(0, lastSlash + 1) else "/"
        return "${parsed.protocol.lowercase()}://${parsed.host.lowercase()}$portPart$basePath"
    }

    private fun ResolveUrl(baseDirUrl: String, target: String): String {
        val trimmed = target.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return try {
            if (trimmed.startsWith("//")) {
                "${URL(baseDirUrl).protocol}:$trimmed"
            } else {
                URL(URL(baseDirUrl), trimmed).toString()
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun ExtractPathnameLower(absoluteUrl: String, fallback: String): String {
        return try {
            URL(absoluteUrl).path.lowercase()
        } catch (_: Exception) {
            fallback.lowercase()
        }
    }

    private fun IsValidHttpUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
    }

    private fun ReadBoundedBytes(body: ResponseBody, maxBytes: Int): ByteArray? {
        val declaredLength = body.contentLength()
        if (declaredLength > maxBytes) return null
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        body.byteStream().use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val headers: Map<String, String>
    )

    private fun ParseHttpRequest(input: InputStream): ParsedHttpRequest? {
        val requestLine = ReadAsciiLine(input, MaxHeaderLineBytes) ?: return null
        if (requestLine.isEmpty()) return null

        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val rawTarget = parts[1]

        val queryIndex = rawTarget.indexOf('?')
        val path = if (queryIndex >= 0) rawTarget.substring(0, queryIndex) else rawTarget
        val queryString = if (queryIndex >= 0) rawTarget.substring(queryIndex + 1) else ""

        val queryParams = HashMap<String, String>()
        if (queryString.isNotEmpty()) {
            for (pair in queryString.split('&')) {
                if (pair.isEmpty()) continue
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val key = pair.substring(0, eq)
                    val rawValue = pair.substring(eq + 1)
                    val value = try {
                        URLDecoder.decode(rawValue, "UTF-8")
                    } catch (_: Exception) {
                        rawValue
                    }
                    queryParams[key] = value
                }
            }
        }

        val headers = HashMap<String, String>()
        var headerCount = 0
        while (headerCount < MaxHeaderCount) {
            val line = ReadAsciiLine(input, MaxHeaderLineBytes) ?: return null
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[name] = value
            }
            headerCount++
        }

        return ParsedHttpRequest(
            method = method,
            path = path,
            queryParams = queryParams,
            headers = headers
        )
    }

    private fun ReadAsciiLine(input: InputStream, maxLength: Int): String? {
        val buffer = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            }
            if (b == '\n'.code) {
                val raw = buffer.toByteArray()
                val end = if (raw.isNotEmpty() && raw[raw.size - 1] == '\r'.code.toByte()) {
                    raw.size - 1
                } else {
                    raw.size
                }
                return String(raw, 0, end, Charsets.ISO_8859_1)
            }
            if (buffer.size() >= maxLength) return null
            buffer.write(b)
        }
    }

    private fun WriteOptionsResponse(output: OutputStream) {
        val headers = linkedMapOf(
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
            "Access-Control-Allow-Headers" to "Range, Content-Type, Authorization",
            "Access-Control-Max-Age" to "86400",
            "Content-Length" to "0",
            "Connection" to "close"
        )
        WriteHttpHead(output, 204, "No Content", headers)
        output.flush()
    }

    private fun WriteJsonError(output: OutputStream, status: Int, message: String, isHead: Boolean) {
        val safeMessage = message.replace("\\", "\\\\").replace("\"", "\\\"")
        val body = """{"success":false,"error":"$safeMessage"}""".toByteArray(Charsets.UTF_8)
        val headers = linkedMapOf(
            "Content-Type" to "application/json; charset=utf-8",
            "Content-Length" to body.size.toString(),
            "Cache-Control" to "no-store",
            "X-Content-Type-Options" to "nosniff",
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
            "Access-Control-Allow-Headers" to "Range, Content-Type, Authorization",
            "Connection" to "close"
        )
        WriteHttpHead(output, status, StatusReason(status), headers)
        if (!isHead) {
            output.write(body)
        }
        output.flush()
    }

    private fun WriteHttpHead(
        output: OutputStream,
        status: Int,
        reason: String,
        headers: Map<String, String>
    ) {
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
        for ((key, value) in headers) {
            sb.append(key).append(": ").append(value).append("\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }

    private fun ClampErrorStatus(status: Int): Int {
        return if (status in 400..599) status else 502
    }

    private fun StatusReason(status: Int): String = when (status) {
        200 -> "OK"
        204 -> "No Content"
        206 -> "Partial Content"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        416 -> "Range Not Satisfiable"
        502 -> "Bad Gateway"
        503 -> "Service Unavailable"
        504 -> "Gateway Timeout"
        else -> "Status $status"
    }

    private fun SanitizeHeaderValue(value: String?): String? {
        if (value == null) return null
        val cleaned = value.replace("\r", "").replace("\n", "").trim()
        return cleaned.ifEmpty { null }
    }

    private fun EncodeBase64Url(value: String): String {
        val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        return Base64.encodeToString(value.toByteArray(Charsets.UTF_8), flags)
    }

    private fun DecodeBase64Url(encoded: String): String? {
        return try {
            val flags = Base64.URL_SAFE or Base64.NO_WRAP
            String(Base64.decode(encoded, flags), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun CloseQuietly(socket: Socket) {
        try {
            socket.close()
        } catch (_: IOException) {
            // Ignore close errors
        }
    }

    companion object {
        private const val LoopbackHost = "127.0.0.1"
        private const val SocketBacklog = 64
        private const val WorkerPoolSize = 12
        private const val ClientSocketTimeoutMs = 30_000
        private const val StreamBufferSize = 16 * 1024
        private const val MaxManifestBytes = 8 * 1024 * 1024
        private const val MaxSubtitleBytes = 5 * 1024 * 1024
        private const val MaxHeaderLineBytes = 8 * 1024
        private const val MaxHeaderCount = 100

        private val Windows1254Charset: Charset = Charset.forName("windows-1254")
        private val LineSplitRegex = Regex("""\r?\n""")
        private val UriAttributeRegex = Regex("""URI="([^"]+)"""")
        private val BandwidthRegex = Regex("""(?<![A-Z-])BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
        private val ResolutionRegex = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
        private val MediaExtRegex = Regex("""\.(ts|m4s|mp4|m4v|m4a|aac|jpg|jpeg|png|webp)$""", RegexOption.IGNORE_CASE)
        private val InferExtRegex = Regex("""\.(ts|m4s|mp4|m4v|m4a|aac|vtt|key)$""", RegexOption.IGNORE_CASE)
        private val SrtTimestampRegex = Regex(
            """((?:\d{2}:)?\d{2}:\d{2}),(\d{3})(\s*-->\s*(?:\d{2}:)?\d{2}:\d{2}),(\d{3})"""
        )
    }
}
