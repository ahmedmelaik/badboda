package com.melaik.badboda.feature.music

import com.melaik.badboda.core.common.tvLeaveWithArrows
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.melaik.badboda.R as CoreR
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.designsystem.AppIcons
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import androidx.compose.material.icons.rounded.Refresh
import org.json.JSONArray

@Serializable
data class RadioStation(
    val id: String,
    val name: String,
    val url: String,
    val favicon: String = "",
    val country: String = "",
    val tags: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val hls: Boolean = false,
)

const val RADIO_PREFIX = "radio:"

enum class RadioCategory { ARABIC, EGYPT, SAUDI, QURAN, WORLD, FAVORITES }

/** Free station directory from radio-browser.info (no account needed). */
object RadioRepository {
    private val servers = listOf(
        "https://de1.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )
    private val cache = mutableMapOf<String, List<RadioStation>>()

    suspend fun stations(category: RadioCategory, query: String): Result<List<RadioStation>> =
        withContext(Dispatchers.IO) {
            val common = "hidebroken=true&order=clickcount&reverse=true&limit=120"
            val path = if (query.isNotBlank()) {
                "/json/stations/search?name=${URLEncoder.encode(query.trim(), "UTF-8")}&$common"
            } else {
                when (category) {
                    RadioCategory.ARABIC -> "/json/stations/search?language=arabic&$common"
                    RadioCategory.EGYPT -> "/json/stations/search?countrycode=EG&$common"
                    RadioCategory.SAUDI -> "/json/stations/search?countrycode=SA&$common"
                    RadioCategory.QURAN -> "/json/stations/search?tag=quran&$common"
                    RadioCategory.WORLD -> "/json/stations/topclick/80?hidebroken=true"
                    RadioCategory.FAVORITES -> return@withContext Result.success(emptyList())
                }
            }
            cache[path]?.let { return@withContext Result.success(it) }
            var last: Throwable? = null
            for (server in servers) {
                val result = runCatching { parse(get(server + path)) }
                result.onSuccess {
                    cache[path] = it
                    return@withContext Result.success(it)
                }
                last = result.exceptionOrNull()
            }
            Result.failure(last ?: IllegalStateException())
        }

    private fun parse(body: String): List<RadioStation> {
        val arr = JSONArray(body)
        val seen = HashSet<String>()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            val name = o.optString("name").trim()
            if (url.isBlank() || name.isBlank() || !seen.add(name.lowercase())) return@mapNotNull null
            RadioStation(
                id = o.optString("stationuuid"),
                name = name,
                url = url,
                favicon = o.optString("favicon"),
                country = o.optString("country"),
                tags = o.optString("tags").split(',').take(3).joinToString(" · "),
                codec = o.optString("codec"),
                bitrate = o.optInt("bitrate"),
                hls = o.optInt("hls") == 1 || url.contains(".m3u8", ignoreCase = true),
            )
        }
    }

    /** Forgets the downloaded lists, so the next look asks the directory again. */
    fun clearCache() = cache.clear()

    /** The station's current address from the directory (stations move their streams now and then). */
    suspend fun refresh(station: RadioStation): RadioStation? = withContext(Dispatchers.IO) {
        if (station.id.isBlank()) return@withContext null
        for (server in servers) {
            val fresh = runCatching { parse(get("$server/json/stations/byuuid/${station.id}")).firstOrNull() }.getOrNull()
            if (fresh != null) return@withContext fresh
        }
        null
    }

    /** Fresh addresses for a list of stations, in one request. */
    suspend fun refreshAll(stations: List<RadioStation>): List<RadioStation> = withContext(Dispatchers.IO) {
        if (stations.isEmpty()) return@withContext stations
        val ids = stations.joinToString(",") { it.id }
        for (server in servers) {
            val fresh = runCatching { parse(get("$server/json/stations/byuuid?uuids=$ids")) }.getOrNull()
            if (fresh != null) {
                val byId = fresh.associateBy { it.id }
                return@withContext stations.map { byId[it.id] ?: it }
            }
        }
        stations
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "BadbodaPlayer/1.0")
        return try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            conn.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            conn.disconnect()
        }
    }
}

fun RadioStation.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(RADIO_PREFIX + id)
    .setUri(url)
    .apply { if (hls) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(name)
            .setArtist(country.ifBlank { tags })
            .setAlbumTitle("Radio")
            .setArtworkUri(favicon.takeIf { it.startsWith("http") }?.let(Uri::parse))
            .setIsPlayable(true)
            .setExtras(Bundle().apply { putString("radio_json", kotlinx.serialization.json.Json.encodeToString(RadioStation.serializer(), this@toMediaItem)) })
            .build(),
    )
    .build()

fun BadbodaMusic.playStations(context: Context, stations: List<RadioStation>, index: Int) {
    if (stations.isEmpty()) return
    cancelQueueFill()
    control(context) { controller ->
        controller.shuffleModeEnabled = false
        controller.setMediaItems(stations.map { it.toMediaItem() }, index.coerceIn(0, stations.lastIndex), 0L)
        controller.prepare()
        controller.play()
    }
}

@Composable
fun RadioScreen(onNavigateUp: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val context = LocalContext.current
    MusicStore.init(context)
    var category by rememberSaveable { mutableStateOf(RadioCategory.ARABIC) }
    var query by rememberSaveable { mutableStateOf("") }
    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val favorites by MusicStore.radioFavorites.collectAsState()
    val bottomPadding = LocalNavigationBottomPadding.current

    LaunchedEffect(category, query, reload) {
        if (query.isNotBlank()) delay(400)
        if (category == RadioCategory.FAVORITES && query.isBlank()) {
            failed = false
            // favourites keep their old addresses: bring them up to date
            val fresh = RadioRepository.refreshAll(MusicStore.radioFavorites.value)
            MusicStore.updateRadioFavorites(fresh)
            loading = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        RadioRepository.stations(category, query)
            .onSuccess { stations = it }
            .onFailure { failed = true; stations = emptyList() }
        loading = false
    }
    val shown = if (category == RadioCategory.FAVORITES && query.isBlank()) favorites else stations

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = loading && stations.isNotEmpty(),
        onRefresh = {
            RadioRepository.clearCache()
            reload++
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        state = com.melaik.badboda.core.common.rememberListSpot("radio:" + category.name + ":" + query),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onNavigateUp) { Icon(AppIcons.ArrowBack, null) }
                Text(stringResource(CoreR.string.badboda_radio), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                // ask the directory again: streams that moved get their new address
                FilledTonalIconButton(onClick = {
                    RadioRepository.clearCache()
                    reload++
                }) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Refresh, stringResource(CoreR.string.badboda_radio_refresh))
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(AppIcons.Search, null) },
                placeholder = { Text(stringResource(CoreR.string.badboda_radio_search)) },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().tvLeaveWithArrows(),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    RadioCategory.ARABIC to CoreR.string.badboda_radio_arabic,
                    RadioCategory.EGYPT to CoreR.string.badboda_radio_egypt,
                    RadioCategory.SAUDI to CoreR.string.badboda_radio_saudi,
                    RadioCategory.QURAN to CoreR.string.badboda_radio_quran,
                    RadioCategory.WORLD to CoreR.string.badboda_radio_world,
                    RadioCategory.FAVORITES to CoreR.string.badboda_radio_favorites,
                ).forEach { (cat, label) ->
                    FilterChip(
                        selected = category == cat && query.isBlank(),
                        onClick = { category = cat; query = "" },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
        when {
            loading -> item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            failed -> item {
                Text(
                    stringResource(CoreR.string.badboda_radio_offline),
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            shown.isEmpty() -> item {
                Text(
                    stringResource(CoreR.string.badboda_radio_empty),
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            else -> items(shown, key = { it.id }) { station ->
                StationRow(
                    station = station,
                    isFavorite = favorites.any { it.id == station.id },
                    onToggleFavorite = { MusicStore.toggleRadioFavorite(station) },
                    onClick = {
                        BadbodaMusic.playStations(context, shown, shown.indexOf(station))
                        onOpenNowPlaying()
                    },
                )
            }
        }
    }
    }
}

@Composable
private fun StationRow(
    station: RadioStation,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Audio, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            if (station.favicon.startsWith("http")) {
                AsyncImage(
                    model = station.favicon,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(52.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                station.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(station.country, station.tags).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) AppIcons.MusicFavorite else AppIcons.MusicFavoriteOutline,
                contentDescription = null,
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
