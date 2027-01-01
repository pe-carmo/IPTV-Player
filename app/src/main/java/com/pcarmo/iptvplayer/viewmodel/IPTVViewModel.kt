package com.pcarmo.iptvplayer.viewmodel

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pcarmo.iptvplayer.BuildConfig
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.data.local.PlaylistEntity
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.ChannelEpg
import com.pcarmo.iptvplayer.model.PlaylistConfig
import com.pcarmo.iptvplayer.model.SeriesEpisode
import com.pcarmo.iptvplayer.repository.IPTVRepository
import com.pcarmo.iptvplayer.update.AppUpdateInfo
import com.pcarmo.iptvplayer.update.UpdateCheckResult
import com.pcarmo.iptvplayer.update.UpdateChecker
import com.pcarmo.iptvplayer.util.FuzzySearch
import com.pcarmo.iptvplayer.util.UrlUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class ContentTab(
    val contentType: String,
) {
    LIVE(Channel.CONTENT_LIVE),
    MOVIES(Channel.CONTENT_VOD),
    SERIES(Channel.CONTENT_SERIES),
}

data class IPTVUiState(
    val channels: List<Channel> = emptyList(),
    val filteredChannels: List<Channel> = emptyList(),
    val favoriteChannels: List<Channel> = emptyList(),
    val recentChannels: List<Channel> = emptyList(),
    val selectedChannel: Channel? = null,
    val selectedChannelResumeMs: Long = 0L,
    val activeChannelEpg: ChannelEpg? = null,
    val categories: List<String> = emptyList(),
    val channelsByCategory: Map<String, List<Channel>> = emptyMap(),
    val selectedSeries: Channel? = null,
    val seriesEpisodes: List<SeriesEpisode> = emptyList(),
    val isLoadingEpisodes: Boolean = false,
    val isXtreamPlaylist: Boolean = false,
    val selectedContentTab: ContentTab = ContentTab.LIVE,
    val isLoading: Boolean = false,
    val loadingStatus: String = "",
    val loadingProgress: Float = 0f,
    val loadingPlaylistId: String? = null,
    val error: String? = null,
    val searchQuery: String = "",
    val selectedGroup: String = "All",
    val selectedCategory: String? = null,
    val currentScreen: Screen = Screen.Home,
    val savedPlaylists: List<PlaylistConfig> = emptyList(),
    val activePlaylistId: String? = null,
    val activePlaylistName: String? = null,
    val activePlaylistExpiresAt: Long? = null,
    val channelListFirstVisibleIndex: Int? = null,
    val channelListFirstVisibleScrollOffset: Int? = null,
    val orientationBeforeStream: Int? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

enum class Screen {
    Home,
    ChannelList,
    VideoPlayer,
    Settings,
    SavedPlaylists,
}

data class UpdateUiState(
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val isUpToDate: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class IPTVViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = IPTVRepository(application)
    private val settingsPrefs = application.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
    private var filterJob: Job? = null
    private var syncJob: Job? = null
    private var favoritesJob: Job? = null
    private var recentJob: Job? = null
    private val staleContentTabs = mutableSetOf<ContentTab>()
    private var savedPlaylistsReturnScreen: Screen = Screen.Settings
    private var activeEpgJob: Job? = null
    private var xmltvJob: Job? = null
    private val requestedEpgKeys = ConcurrentHashMap.newKeySet<String>()

    private val _uiState =
        MutableStateFlow(
            IPTVUiState(
                themeMode = loadSavedThemeMode(),
            ),
        )
    val uiState: StateFlow<IPTVUiState> = _uiState.asStateFlow()

    private val _epgByChannelId = MutableStateFlow<Map<String, ChannelEpg>>(emptyMap())
    val epgByChannelId: StateFlow<Map<String, ChannelEpg>> = _epgByChannelId.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private var updateJob: Job? = null
    private var downloadJob: Job? = null
    private var cachedApkFile: java.io.File? = null
    private var cachedApkVersionCode: Int? = null

    init {
        viewModelScope.launch {
            repository.observeSavedPlaylists().collect { playlists ->
                _uiState.value =
                    _uiState.value.copy(
                        savedPlaylists = playlists.map { it.toPlaylistConfig() },
                    )
            }
        }

        viewModelScope.launch {
            repository.observeActivePlaylist().collect { active ->
                val isXtream = active?.type.equals(PlaylistEntity.TYPE_XTREAM, ignoreCase = true)
                val nextTab = if (isXtream) _uiState.value.selectedContentTab else ContentTab.LIVE
                _uiState.value =
                    _uiState.value.copy(
                        activePlaylistId = active?.id,
                        activePlaylistName = active?.displayName,
                        activePlaylistExpiresAt = active?.expiresAt,
                        isXtreamPlaylist = isXtream,
                        selectedContentTab = nextTab,
                    )
                observeUserChannelLists(active?.id, nextTab.contentType)
            }
        }

        viewModelScope.launch {
            try {
                repository.migrateLegacyPlaylistsIfNeeded()
                val active = repository.getActivePlaylist()
                if (_uiState.value.channels.isEmpty() && active != null) {
                    syncPlaylist(active.id, forceRefresh = false, targetScreen = null)
                }
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
                        error = "Failed to initialize playlists: ${e.message}",
                    )
            }
        }

        checkForUpdates(manual = false)
    }

    fun navigateToHome() {
        _uiState.value =
            _uiState.value.copy(
                currentScreen = Screen.Home,
                selectedCategory = null,
                searchQuery = "",
                selectedSeries = null,
                seriesEpisodes = emptyList(),
                error = null,
            )
    }

    fun navigateToSettings() {
        _uiState.value =
            _uiState.value.copy(
                currentScreen = Screen.Settings,
                error = null,
            )
    }

    fun navigateToSavedPlaylists(returnTo: Screen = Screen.Settings) {
        savedPlaylistsReturnScreen = returnTo
        _uiState.value =
            _uiState.value.copy(
                currentScreen = Screen.SavedPlaylists,
                error = null,
            )
    }

    fun navigateBackFromSavedPlaylists() {
        _uiState.value =
            _uiState.value.copy(
                currentScreen = savedPlaylistsReturnScreen,
                error = null,
            )
    }

    fun setThemeMode(mode: ThemeMode) {
        settingsPrefs.edit { putString(KEY_THEME_MODE, mode.name) }
        _uiState.value = _uiState.value.copy(themeMode = mode)
    }

    private fun loadSavedThemeMode(): ThemeMode {
        val raw = settingsPrefs.getString(KEY_THEME_MODE, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun addM3UPlaylist(
        name: String,
        url: String,
        epgUrl: String = "",
    ) {
        UrlUtils.parseXtreamFromM3U(url)?.let { (host, username, password) ->
            val displayName = name.ifBlank { "$username@$host" }
            addXtreamFromDialog(displayName, host, username, password)
            return
        }

        val trimmedUrl = url.trim()
        val entity =
            PlaylistEntity(
                id = trimmedUrl,
                displayName = name.ifBlank { "M3U" },
                type = PlaylistEntity.TYPE_M3U,
                urlOrHost = trimmedUrl,
                epgUrl = epgUrl.trim().takeIf { it.isNotBlank() },
            )
        saveAndActivatePlaylist(entity, forceRefresh = true)
    }

    fun addSamplePlaylist() {
        addM3UPlaylist(name = "Sample", url = "https://iptv-org.github.io/iptv/index.country.m3u")
    }

    fun addXtreamFromDialog(
        name: String,
        host: String,
        username: String,
        password: String,
    ) {
        val trimmedHost = host.trim()
        val trimmedUser = username.trim()
        val trimmedPass = password.trim()
        val id = "xtream:$trimmedHost:$trimmedUser"

        val entity =
            PlaylistEntity(
                id = id,
                displayName = name.ifBlank { "Xtream Playlist" },
                type = PlaylistEntity.TYPE_XTREAM,
                urlOrHost = trimmedHost,
                username = trimmedUser,
                password = trimmedPass,
            )
        saveAndActivatePlaylist(entity, forceRefresh = true)
    }

    fun updateM3UPlaylist(
        oldId: String,
        name: String,
        url: String,
        epgUrl: String = "",
    ) {
        UrlUtils.parseXtreamFromM3U(url)?.let { (host, username, password) ->
            val displayName = name.ifBlank { "$username@$host" }
            updateXtreamPlaylist(oldId, displayName, host, username, password)
            return
        }

        val trimmedUrl = url.trim()
        val trimmedEpg = epgUrl.trim().takeIf { it.isNotBlank() }
        viewModelScope.launch {
            val existing = repository.getPlaylistById(oldId)
            val wasActive = existing?.isActive == true || _uiState.value.activePlaylistId == oldId
            val updated =
                PlaylistEntity(
                    id = trimmedUrl,
                    displayName = name.ifBlank { "M3U" },
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = trimmedUrl,
                    epgUrl = trimmedEpg,
                    isActive = wasActive,
                    lastSyncedAt = if (trimmedUrl == oldId) existing?.lastSyncedAt ?: 0L else 0L,
                )
            repository.savePlaylist(updated)
            if (trimmedUrl != oldId) {
                repository.removePlaylist(oldId)
            }
            if (wasActive) {
                activateAndSync(updated.id, forceRefresh = true)
            }
        }
    }

    fun updateXtreamPlaylist(
        oldId: String,
        name: String,
        host: String,
        username: String,
        password: String,
    ) {
        val trimmedHost = host.trim()
        val trimmedUser = username.trim()
        val trimmedPass = password.trim()
        val newId = "xtream:$trimmedHost:$trimmedUser"

        viewModelScope.launch {
            val existing = repository.getPlaylistById(oldId)
            val wasActive = existing?.isActive == true || _uiState.value.activePlaylistId == oldId
            val sameId = newId == oldId
            val updated =
                PlaylistEntity(
                    id = newId,
                    displayName = name.ifBlank { "Xtream Playlist" },
                    type = PlaylistEntity.TYPE_XTREAM,
                    urlOrHost = trimmedHost,
                    username = trimmedUser,
                    password = trimmedPass,
                    preferredExtension = if (sameId) existing?.preferredExtension else null,
                    isActive = wasActive,
                    lastSyncedAt = if (sameId) existing?.lastSyncedAt ?: 0L else 0L,
                    expiresAt = if (sameId) existing?.expiresAt else null,
                )
            repository.savePlaylist(updated)
            if (!sameId) {
                repository.removePlaylist(oldId)
            }
            if (wasActive) {
                activateAndSync(updated.id, forceRefresh = true)
            }
        }
    }

    private fun saveAndActivatePlaylist(
        playlist: PlaylistEntity,
        forceRefresh: Boolean,
    ) {
        viewModelScope.launch {
            repository.savePlaylist(playlist)
            activateAndSync(playlist.id, forceRefresh = forceRefresh)
        }
    }

    fun setActivePlaylist(id: String) {
        viewModelScope.launch {
            activateAndSync(id, forceRefresh = false)
        }
    }

    private suspend fun activateAndSync(
        id: String,
        forceRefresh: Boolean,
    ) {
        repository.setActivePlaylist(id)
        val active = repository.getPlaylistById(id)
        val isXtream = active?.type.equals(PlaylistEntity.TYPE_XTREAM, ignoreCase = true)
        staleContentTabs.clear()
        requestedEpgKeys.clear()
        xmltvJob?.cancel()
        _epgByChannelId.value = emptyMap()
        _uiState.value =
            _uiState.value.copy(
                activePlaylistId = id,
                activePlaylistName = active?.displayName,
                activePlaylistExpiresAt = active?.expiresAt,
                isXtreamPlaylist = isXtream,
                selectedContentTab = ContentTab.LIVE,
                selectedSeries = null,
                seriesEpisodes = emptyList(),
                activeChannelEpg = null,
                categories = emptyList(),
                channelsByCategory = emptyMap(),
                loadingPlaylistId = id,
                channels = emptyList(),
                filteredChannels = emptyList(),
                selectedCategory = null,
                selectedGroup = "All",
                searchQuery = "",
                error = null,
            )
        observeUserChannelLists(id, ContentTab.LIVE.contentType)
        syncPlaylist(
            playlistId = id,
            forceRefresh = forceRefresh,
            contentType = ContentTab.LIVE.contentType,
            targetScreen = Screen.Home,
        )
    }

    fun selectContentTab(tab: ContentTab) {
        val current = _uiState.value
        val activeId = current.activePlaylistId ?: return
        val forceRefresh = staleContentTabs.remove(tab)

        if (!forceRefresh && current.selectedContentTab == tab && current.channels.isNotEmpty()) {
            _uiState.value =
                current.copy(
                    currentScreen = Screen.ChannelList,
                    selectedCategory = null,
                    selectedGroup = "All",
                    searchQuery = "",
                    selectedSeries = null,
                    seriesEpisodes = emptyList(),
                    filteredChannels = current.channels,
                    channelListFirstVisibleIndex = 0,
                    channelListFirstVisibleScrollOffset = 0,
                    error = null,
                )
            return
        }

        _uiState.value =
            current.copy(
                currentScreen = Screen.ChannelList,
                selectedContentTab = tab,
                selectedCategory = null,
                selectedGroup = "All",
                searchQuery = "",
                selectedSeries = null,
                seriesEpisodes = emptyList(),
                channels = emptyList(),
                filteredChannels = emptyList(),
                categories = emptyList(),
                channelsByCategory = emptyMap(),
                channelListFirstVisibleIndex = 0,
                channelListFirstVisibleScrollOffset = 0,
                error = null,
            )
        observeUserChannelLists(activeId, tab.contentType)
        syncPlaylist(
            playlistId = activeId,
            forceRefresh = forceRefresh,
            contentType = tab.contentType,
            targetScreen = Screen.ChannelList,
        )
    }

    fun removePlaylist(id: String) {
        viewModelScope.launch {
            repository.removePlaylist(id)
            if (_uiState.value.activePlaylistId == id) {
                syncJob?.cancel()
                staleContentTabs.clear()
                _uiState.value =
                    _uiState.value.copy(
                        activePlaylistId = null,
                        activePlaylistName = null,
                        activePlaylistExpiresAt = null,
                        channels = emptyList(),
                        filteredChannels = emptyList(),
                        categories = emptyList(),
                        channelsByCategory = emptyMap(),
                        selectedCategory = null,
                        selectedGroup = "All",
                        searchQuery = "",
                        error = null,
                    )
            }
        }
    }

    private fun syncPlaylist(
        playlistId: String,
        forceRefresh: Boolean,
        contentType: String = _uiState.value.selectedContentTab.contentType,
        targetScreen: Screen? = null,
    ) {
        syncJob?.cancel()
        syncJob =
            viewModelScope.launch {
                val loadingText = getApplication<Application>().getString(R.string.loading)
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = true,
                        error = null,
                        loadingStatus = loadingText,
                        loadingProgress = if (forceRefresh) 0.25f else 0.5f,
                    )
                try {
                    val channels =
                        repository.syncContent(
                            playlistId = playlistId,
                            contentType = contentType,
                            forceRefresh = forceRefresh,
                        )
                    val (cats, grouped) =
                        withContext(Dispatchers.Default) {
                            val seen = LinkedHashSet<String>()
                            val map = LinkedHashMap<String, MutableList<Channel>>()
                            for (ch in channels) {
                                val g = ch.group
                                if (g.isNotBlank()) {
                                    seen.add(g)
                                    map.getOrPut(g) { ArrayList() }.add(ch)
                                }
                            }
                            Pair(seen.toList(), map as Map<String, List<Channel>>)
                        }
                    _uiState.value =
                        _uiState.value.copy(
                            channels = channels,
                            filteredChannels = channels,
                            categories = cats,
                            channelsByCategory = grouped,
                            isLoading = false,
                            loadingStatus = "",
                            loadingProgress = 1.0f,
                            currentScreen = targetScreen ?: _uiState.value.currentScreen,
                            loadingPlaylistId = null,
                        )
                    if (_uiState.value.selectedCategory != null || _uiState.value.searchQuery.isNotBlank()) {
                        filterChannels()
                    }
                    if (contentType == Channel.CONTENT_LIVE) {
                        preloadXmltv(playlistId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.value =
                        _uiState.value.copy(
                            isLoading = false,
                            loadingStatus = "",
                            loadingProgress = 0f,
                            error = "Failed to load channels: ${e.message}",
                            loadingPlaylistId = null,
                        )
                }
            }
    }

    fun selectChannel(channel: Channel) {
        if (channel.contentType == Channel.CONTENT_SERIES && channel.url.isBlank()) {
            openSeries(channel)
            return
        }

        viewModelScope.launch {
            val savedResume =
                if (channel.contentType != Channel.CONTENT_LIVE) {
                    val fromProgress = repository.getResumePosition(channel.url)
                    if (fromProgress > 0L) fromProgress else channel.resumePositionMs
                } else {
                    0L
                }
            val cachedEpg = _epgByChannelId.value[channel.id.lowercase()]
            _uiState.value =
                _uiState.value.copy(
                    orientationBeforeStream =
                        getApplication<Application>().resources.configuration.orientation,
                    selectedChannel = channel,
                    selectedChannelResumeMs = savedResume,
                    activeChannelEpg = cachedEpg,
                    selectedSeries = null,
                    currentScreen = Screen.VideoPlayer,
                )
            if (channel.dbId > 0L) {
                repository.recordChannelWatched(channel.dbId)
            }
            if (channel.contentType == Channel.CONTENT_LIVE && channel.id.isNotBlank()) {
                loadActiveChannelEpg(channel)
            }
        }
    }

    fun requestEpgForChannel(channel: Channel) {
        val playlistId = _uiState.value.activePlaylistId ?: return
        if (channel.contentType != Channel.CONTENT_LIVE || channel.id.isBlank()) return
        val key = channel.id.lowercase()
        if (_epgByChannelId.value.containsKey(key)) return
        val requestKey = "$playlistId:$key"
        if (!requestedEpgKeys.add(requestKey)) return

        viewModelScope.launch {
            val epg = repository.getChannelEpg(playlistId, channel)
            if (epg != null && _uiState.value.activePlaylistId == playlistId) {
                _epgByChannelId.value = _epgByChannelId.value + (key to epg)
            }
        }
    }

    private fun loadActiveChannelEpg(channel: Channel) {
        val playlistId = _uiState.value.activePlaylistId ?: return
        activeEpgJob?.cancel()
        activeEpgJob =
            viewModelScope.launch {
                val epg = repository.getChannelEpg(playlistId, channel)
                if (_uiState.value.selectedChannel?.url == channel.url) {
                    if (epg != null) {
                        val key = channel.id.lowercase()
                        _epgByChannelId.value = _epgByChannelId.value + (key to epg)
                    }
                    _uiState.value = _uiState.value.copy(activeChannelEpg = epg)
                }
            }
    }

    private fun preloadXmltv(playlistId: String) {
        xmltvJob?.cancel()
        xmltvJob =
            viewModelScope.launch {
                val guide = repository.loadXmltvForPlaylist(playlistId)
                if (guide.isNotEmpty() && _uiState.value.activePlaylistId == playlistId) {
                    _epgByChannelId.value = _epgByChannelId.value + guide
                }
            }
    }

    fun openSeries(series: Channel) {
        val playlistId = _uiState.value.activePlaylistId ?: return
        _uiState.value =
            _uiState.value.copy(
                selectedSeries = series,
                seriesEpisodes = emptyList(),
                isLoadingEpisodes = true,
            )
        viewModelScope.launch {
            if (series.dbId > 0L) {
                repository.recordChannelWatched(series.dbId)
            }
            val episodes =
                runCatching {
                    repository.getSeriesEpisodes(
                        playlistId = playlistId,
                        seriesId = series.id,
                        seriesName = series.name,
                        cover = series.logo,
                    )
                }.getOrDefault(emptyList())
            _uiState.value =
                _uiState.value.copy(
                    seriesEpisodes = episodes,
                    isLoadingEpisodes = false,
                )
        }
    }

    fun dismissSeriesDialog() {
        _uiState.value =
            _uiState.value.copy(
                selectedSeries = null,
                seriesEpisodes = emptyList(),
                isLoadingEpisodes = false,
            )
    }

    fun playSeriesEpisode(episode: SeriesEpisode) {
        selectChannel(episode.toPlayableChannel())
    }

    fun savePlaybackProgress(
        channel: Channel,
        positionMs: Long,
        durationMs: Long,
    ) {
        if (channel.contentType == Channel.CONTENT_LIVE || channel.url.isBlank()) return
        viewModelScope.launch {
            repository.saveResumePosition(
                streamUrl = channel.url,
                channelDbId = channel.dbId,
                positionMs = positionMs,
                durationMs = durationMs,
            )
        }
    }

    fun switchToNextChannel() {
        switchChannelByOffset(1)
    }

    fun switchToPreviousChannel() {
        switchChannelByOffset(-1)
    }

    private fun switchChannelByOffset(offset: Int) {
        val current = _uiState.value
        val activeChannel = current.selectedChannel ?: return
        val list = current.filteredChannels.ifEmpty { current.channels }
        if (list.size <= 1) return
        val index =
            list.indexOfFirst {
                (activeChannel.dbId > 0L && it.dbId == activeChannel.dbId) || it.url == activeChannel.url
            }
        if (index == -1) return
        val nextIndex = (index + offset + list.size) % list.size
        selectChannel(list[nextIndex])
    }

    fun toggleFavorite(channel: Channel) {
        if (channel.dbId <= 0L) return
        val newFavorite = !channel.isFavorite

        val current = _uiState.value
        val updatedChannels =
            current.channels.map { ch ->
                if (ch.dbId == channel.dbId) ch.copy(isFavorite = newFavorite) else ch
            }
        val updatedFiltered =
            current.filteredChannels.map { ch ->
                if (ch.dbId == channel.dbId) ch.copy(isFavorite = newFavorite) else ch
            }
        val updatedSelected =
            current.selectedChannel?.let { sel ->
                if (sel.dbId == channel.dbId) sel.copy(isFavorite = newFavorite) else sel
            }
        val updatedByCategory =
            if (channel.group.isNotBlank() && current.channelsByCategory.containsKey(channel.group)) {
                val updatedGroup =
                    current.channelsByCategory[channel.group].orEmpty().map { ch ->
                        if (ch.dbId == channel.dbId) ch.copy(isFavorite = newFavorite) else ch
                    }
                current.channelsByCategory + (channel.group to updatedGroup)
            } else {
                current.channelsByCategory
            }
        _uiState.value =
            current.copy(
                channels = updatedChannels,
                filteredChannels = updatedFiltered,
                channelsByCategory = updatedByCategory,
                selectedChannel = updatedSelected,
            )

        viewModelScope.launch {
            repository.setFavorite(channel.dbId, newFavorite)
        }
    }

    private fun observeUserChannelLists(
        playlistId: String?,
        contentType: String = _uiState.value.selectedContentTab.contentType,
    ) {
        favoritesJob?.cancel()
        recentJob?.cancel()

        if (playlistId == null) {
            _uiState.value =
                _uiState.value.copy(
                    favoriteChannels = emptyList(),
                    recentChannels = emptyList(),
                )
            return
        }

        favoritesJob =
            viewModelScope.launch {
                repository.observeFavorites(playlistId, contentType).collect { favorites ->
                    _uiState.value = _uiState.value.copy(favoriteChannels = favorites)
                    if (_uiState.value.selectedCategory == CATEGORY_FAVORITES) {
                        filterChannels()
                    }
                }
            }

        recentJob =
            viewModelScope.launch {
                repository.observeRecentlyWatched(playlistId, contentType).collect { recent ->
                    _uiState.value = _uiState.value.copy(recentChannels = recent)
                    if (_uiState.value.selectedCategory == CATEGORY_RECENT) {
                        filterChannels()
                    }
                }
            }
    }

    fun saveChannelListScroll(
        index: Int,
        offset: Int,
    ) {
        _uiState.value =
            _uiState.value.copy(
                channelListFirstVisibleIndex = index,
                channelListFirstVisibleScrollOffset = offset,
            )
    }

    fun clearSelectedChannel() {
        _uiState.value =
            _uiState.value.copy(
                selectedChannel = null,
                currentScreen = Screen.ChannelList,
            )
    }

    fun navigateToChannelList() {
        _uiState.value =
            _uiState.value.copy(
                currentScreen = Screen.ChannelList,
                filteredChannels = _uiState.value.channels,
                channelListFirstVisibleIndex = 0,
                channelListFirstVisibleScrollOffset = 0,
            )
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        filterChannels()
    }

    fun selectGroup(group: String) {
        _uiState.value =
            _uiState.value.copy(
                selectedGroup = group,
                selectedCategory = group,
            )
        filterChannels()
    }

    fun clearSelectedCategory() {
        _uiState.value =
            _uiState.value.copy(
                selectedCategory = null,
                searchQuery = "",
            )
        filterChannels()
    }

    private fun filterChannels() {
        filterJob?.cancel()
        val currentState = _uiState.value
        val channels = currentState.channels
        val group = currentState.selectedCategory ?: currentState.selectedGroup
        val query = currentState.searchQuery
        val groupChannels =
            when (group) {
                "All" -> channels
                CATEGORY_FAVORITES -> currentState.favoriteChannels
                CATEGORY_RECENT -> currentState.recentChannels
                else -> currentState.channelsByCategory[group].orEmpty()
            }

        if (query.isBlank()) {
            _uiState.value = currentState.copy(filteredChannels = groupChannels)
            return
        }

        filterJob =
            viewModelScope.launch {
                val filtered =
                    withContext(Dispatchers.Default) {
                        FuzzySearch.search(query, groupChannels, { it.name })
                    }
                _uiState.value = _uiState.value.copy(filteredChannels = filtered)
            }
    }

    suspend fun validateXtream(
        host: String,
        username: String,
        password: String,
    ): Boolean =
        try {
            val result = repository.testXtreamConnection(host, username, password)
            result.isSuccess && result.getOrNull() == true
        } catch (_: Exception) {
            false
        }

    suspend fun validateM3U(url: String): Boolean =
        UrlUtils.parseXtreamFromM3U(url)?.let { (host, user, pass) ->
            validateXtream(host, user, pass)
        } ?: repository.validateM3U(url)

    fun refreshCurrentPlaylist() {
        val current = _uiState.value
        val activePlaylistId = current.activePlaylistId ?: return
        if (current.currentScreen == Screen.Home) {
            if (current.isXtreamPlaylist) {
                staleContentTabs.add(ContentTab.MOVIES)
                staleContentTabs.add(ContentTab.SERIES)
            }
            _uiState.value = current.copy(selectedContentTab = ContentTab.LIVE)
            observeUserChannelLists(activePlaylistId, ContentTab.LIVE.contentType)
            syncPlaylist(
                playlistId = activePlaylistId,
                forceRefresh = true,
                contentType = ContentTab.LIVE.contentType,
                targetScreen = null,
            )
        } else {
            syncPlaylist(
                playlistId = activePlaylistId,
                forceRefresh = true,
                contentType = current.selectedContentTab.contentType,
                targetScreen = Screen.ChannelList,
            )
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_updateState.value.isChecking || _updateState.value.isDownloading) return
        updateJob?.cancel()
        updateJob =
            viewModelScope.launch {
                _updateState.value =
                    _updateState.value.copy(
                        isChecking = true,
                        isUpToDate = false,
                        statusMessage = null,
                        errorMessage = null,
                    )
                val result =
                    UpdateChecker.checkForUpdate(
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        currentVersionName = BuildConfig.VERSION_NAME,
                    )
                when (result) {
                    is UpdateCheckResult.Available -> {
                        val dismissedCode = settingsPrefs.getInt(KEY_DISMISSED_UPDATE_CODE, -1)
                        val shouldPrompt = manual || result.info.versionCode != dismissedCode
                        _updateState.value =
                            _updateState.value.copy(
                                isChecking = false,
                                availableUpdate = result.info,
                                showUpdateDialog = shouldPrompt,
                                isUpToDate = false,
                                errorMessage = null,
                            )
                    }
                    is UpdateCheckResult.UpToDate -> {
                        _updateState.value =
                            _updateState.value.copy(
                                isChecking = false,
                                availableUpdate = null,
                                showUpdateDialog = false,
                                isUpToDate = true,
                                errorMessage = null,
                            )
                    }
                    is UpdateCheckResult.Error -> {
                        _updateState.value =
                            _updateState.value.copy(
                                isChecking = false,
                                errorMessage =
                                    if (manual) {
                                        getApplication<Application>().getString(R.string.update_check_failed)
                                    } else {
                                        null
                                    },
                            )
                    }
                }
            }
    }

    fun dismissUpdateDialog() {
        _updateState.value = _updateState.value.copy(showUpdateDialog = false)
    }

    fun ignoreCurrentUpdate() {
        val code = _updateState.value.availableUpdate?.versionCode
        if (code != null) {
            settingsPrefs.edit { putInt(KEY_DISMISSED_UPDATE_CODE, code) }
        }
        _updateState.value = _updateState.value.copy(showUpdateDialog = false)
    }

    fun startUpdateInstall() {
        val info = _updateState.value.availableUpdate ?: return
        if (_updateState.value.isDownloading) return

        val app = getApplication<Application>()
        val existingFile = cachedApkFile
        if (cachedApkVersionCode == info.versionCode && existingFile != null && existingFile.exists()) {
            val started = UpdateChecker.installApk(app, existingFile)
            _updateState.value =
                _updateState.value.copy(
                    statusMessage =
                        if (started) null else app.getString(R.string.install_permission_needed),
                )
            return
        }

        downloadJob?.cancel()
        downloadJob =
            viewModelScope.launch {
                _updateState.value =
                    _updateState.value.copy(
                        isDownloading = true,
                        downloadProgress = 0f,
                        statusMessage = null,
                        errorMessage = null,
                    )
                try {
                    val file =
                        UpdateChecker.downloadApk(app, info.downloadUrl) { progress ->
                            _updateState.value = _updateState.value.copy(downloadProgress = progress)
                        }
                    cachedApkFile = file
                    cachedApkVersionCode = info.versionCode
                    val started = UpdateChecker.installApk(app, file)
                    _updateState.value =
                        _updateState.value.copy(
                            isDownloading = false,
                            downloadProgress = 1f,
                            statusMessage =
                                if (started) null else app.getString(R.string.install_permission_needed),
                        )
                } catch (_: Exception) {
                    _updateState.value =
                        _updateState.value.copy(
                            isDownloading = false,
                            downloadProgress = 0f,
                            errorMessage = app.getString(R.string.update_download_failed),
                        )
                }
            }
    }

    companion object {
        const val CATEGORY_FAVORITES = "__FAVORITES__"
        const val CATEGORY_RECENT = "__RECENT__"
        private const val SETTINGS_PREFS = "app_settings"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DISMISSED_UPDATE_CODE = "dismissed_update_code"
    }
}
