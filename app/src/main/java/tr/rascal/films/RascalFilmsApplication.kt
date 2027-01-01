package tr.rascal.films

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import tr.rascal.films.Core.Cast.DlnaCastManager
import tr.rascal.films.Core.Storage.LocalMovieDatabase
import tr.rascal.films.Core.Storage.LocalPreferences
import tr.rascal.films.Core.Stream.LocalLinkRefresher
import tr.rascal.films.Core.Stream.LocalStreamExtractor
import tr.rascal.films.Core.Stream.LocalStreamProxyServer
import tr.rascal.films.Core.Stream.RefererRegistry
import java.io.File
import java.util.concurrent.TimeUnit

/** Standalone DI container + tuned Coil ImageLoader scoped to Application lifetime. */
class RascalFilmsApplication : Application(), ImageLoaderFactory {
    lateinit var Prefs: LocalPreferences
        private set
    lateinit var MovieDb: LocalMovieDatabase
        private set
    lateinit var HttpClient: OkHttpClient
        private set
    lateinit var RefererStore: RefererRegistry
        private set
    lateinit var StreamExtractor: LocalStreamExtractor
        private set
    lateinit var LinkRefresher: LocalLinkRefresher
        private set
    lateinit var StreamProxy: LocalStreamProxyServer
        private set
    lateinit var CastManager: DlnaCastManager
        private set

    override fun onCreate() {
        super.onCreate()
        Prefs = LocalPreferences(this)
        MovieDb = LocalMovieDatabase(this)
        HttpClient = OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 24
                },
            )
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
        RefererStore = RefererRegistry()
        StreamExtractor = LocalStreamExtractor(HttpClient, RefererStore)
        LinkRefresher = LocalLinkRefresher(HttpClient, MovieDb, StreamExtractor)
        StreamProxy = LocalStreamProxyServer(HttpClient, RefererStore)
        CastManager = DlnaCastManager(this, HttpClient)
        runCatching { StreamProxy.Start() }
    }

    override fun newImageLoader(): ImageLoader {
        val imageHttp = OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 24
                },
            )
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageHttp)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "poster_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }

    override fun onTerminate() {
        runCatching { StreamProxy.Stop() }
        super.onTerminate()
    }
}
