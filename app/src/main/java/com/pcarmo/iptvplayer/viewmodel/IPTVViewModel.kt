package com.pcarmo.iptvplayer.viewmodel

import android.app.Application
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.PlaylistConfig
import com.pcarmo.iptvplayer.model.XtreamConfig
import com.pcarmo.iptvplayer.repository.IPTVRepository
import com.pcarmo.iptvplayer.util.FuzzySearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class IPTVUiState(
    val channels: List<Channel> = emptyList(),
    val filteredChannels: List<Channel> = emptyList(),
    val selectedChannel: Channel? = null,
    val isLoading: Boolean = false,
    val loadingStatus: String = "",
    val loadingProgress: Float = 0f,
    val loadingPlaylistId: String? = null,
    val error: String? = null,
    val searchQuery: String = "",
    val selectedGroup: String = "All",
    val selectedCategory: String? = null,
    val currentScreen: Screen = Screen.ChannelList,
    val savedPlaylists: List<PlaylistConfig> = emptyList(),
    val activePlaylistId: String? = null,
    val channelListFirstVisibleIndex: Int? = null,
    val channelListFirstVisibleScrollOffset: Int? = null,
    val orientationBeforeStream: Int? = null,
)

enum class Screen {
    ChannelList,
    VideoPlayer,
    SavedPlaylists,
}

class IPTVViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = IPTVRepository(application)
    private val gson = Gson()
    private var filterJob: Job? = null

    private val _uiState = MutableStateFlow(IPTVUiState())
    val uiState: StateFlow<IPTVUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                loadSavedPlaylists()

                val activeId = repository.getActivePlaylistId()
                val playlists = repository.getAllSavedPlaylists()
                if (_uiState.value.channels.isEmpty() && activeId != null) {
                    val active = playlists.find { it.id == activeId }
                    when (active?.type) {
                        "M3U" -> loadChannelsFromUrl(active.data)
                        "Xtream" ->
                            runCatching { gson.fromJson(active.data, XtreamConfig::class.java) }
                                .getOrNull()
                                ?.let { cfg -> loadChannelsFromXtream(cfg) }
                    }
                }
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
                        error = "Failed to initialize playlists: ${e.message}",
                    )
            }
        }
    }

    private fun loadSavedPlaylists() {
        val playlists = repository.getAllSavedPlaylists()
        val activeId = repository.getActivePlaylistId()
        _uiState.value =
            _uiState.value.copy(
                savedPlaylists = playlists,
                activePlaylistId = activeId,
            )
    }

    fun navigateToSavedPlaylists() {
        loadSavedPlaylists()
        _uiState.value =
            _uiState.value.copy(
                currentScreen = Screen.SavedPlaylists,
                error = null,
            )
    }

    fun addPlaylist(playlist: PlaylistConfig) {
        repository.savePlaylistConfig(playlist)
        loadSavedPlaylists()
    }

    fun addM3UPlaylist(
        name: String,
        url: String,
    ) {
        parseXtreamFromM3U(url)?.let { (host, username, password) ->
            val displayName = name.ifBlank { "$username@$host" }
            addXtreamFromDialog(displayName, host, username, password)
            return
        }

        val id = url.trim()
        val cfg =
            PlaylistConfig(
                id = id,
                displayName = name.ifBlank { "M3U" },
                type = "M3U",
                data = url.trim(),
            )
        addPlaylist(cfg)
        setActivePlaylist(id)
    }

    fun addSamplePlaylist() {
        addM3UPlaylist(name = "Sample", url = "https://iptv-org.github.io/iptv/index.country.m3u")
    }

    private fun parseXtreamFromM3U(url: String): Triple<String, String, String>? =
        runCatching {
            val uri = url.trim().toUri()
            val scheme = uri.scheme ?: return null
            val authority = uri.authority ?: return null
            val username =
                uri.getQueryParameter("username")
                    ?: uri.getQueryParameter("user")
                    ?: return null
            val password =
                uri.getQueryParameter("password")
                    ?: uri.getQueryParameter("pass")
                    ?: return null

            val host = "$scheme://$authority/"
            Triple(host, username, password)
        }.getOrNull()

    fun addXtreamFromDialog(
        name: String,
        host: String,
        username: String,
        password: String,
    ) {
        val config =
            XtreamConfig(
                id = System.currentTimeMillis(),
                name = name.ifBlank { "Xtream Playlist" },
                host = host.trim(),
                username = username.trim(),
                password = password.trim(),
            )

        val id = "xtream:${host.trim()}:${username.trim()}"
        val playlistConfig =
            PlaylistConfig(
                id = id,
                displayName = name.ifBlank { config.name },
                type = "Xtream",
                data = gson.toJson(config),
            )

        addPlaylist(playlistConfig)
        setActivePlaylist(id)
    }

    fun setActivePlaylist(id: String) {
        repository.setActivePlaylist(id)
        val playlists = repository.getAllSavedPlaylists()
        val selected = playlists.find { it.id == id }
        loadSavedPlaylists()

        _uiState.value =
            _uiState.value.copy(
                loadingPlaylistId = id,
                channels = emptyList(),
                filteredChannels = emptyList(),
                selectedCategory = null,
                selectedGroup = "All",
                searchQuery = "",
                error = null,
            )
        selected?.let { pl ->
            when (pl.type) {
                "M3U" -> loadChannelsFromUrl(pl.data, forceRefresh = true)
                "Xtream" ->
                    runCatching { gson.fromJson(pl.data, XtreamConfig::class.java) }
                        .getOrNull()
                        ?.let { cfg -> loadChannelsFromXtream(cfg, forceRefresh = true) }
                else -> {
                    _uiState.value =
                        _uiState.value.copy(
                            loadingPlaylistId = null,
                            error = "Unsupported playlist type: ${pl.type}",
                        )
                }
            }
        }
    }

    fun removePlaylist(id: String) {
        repository.removePlaylist(id)
        if (_uiState.value.activePlaylistId == id) {
            _uiState.value =
                _uiState.value.copy(
                    activePlaylistId = null,
                    channels = emptyList(),
                    filteredChannels = emptyList(),
                    selectedCategory = null,
                    selectedGroup = "All",
                    searchQuery = "",
                    error = null,
                )
        }
        loadSavedPlaylists()
    }

    fun loadChannelsFromUrl(
        url: String,
        forceRefresh: Boolean = false,
    ) {
        viewModelScope.launch {
            val loadingText = getApplication<Application>().getString(R.string.loading)
            _uiState.value =
                _uiState.value.copy(
                    isLoading = true,
                    error = null,
                    loadingStatus = loadingText,
                    loadingProgress = 0.25f,
                )
            try {
                val channels = repository.loadChannelsFromUrl(url, forceRefresh)
                _uiState.value =
                    _uiState.value.copy(
                        channels = channels,
                        filteredChannels = channels,
                        isLoading = false,
                        loadingStatus = "",
                        loadingProgress = 1.0f,
                        currentScreen = Screen.ChannelList,
                        loadingPlaylistId = null,
                    )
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

    fun loadChannelsFromXtream(
        config: XtreamConfig,
        forceRefresh: Boolean = false,
    ) {
        viewModelScope.launch {
            val loadingText = getApplication<Application>().getString(R.string.loading)
            _uiState.value =
                _uiState.value.copy(
                    isLoading = true,
                    error = null,
                    loadingStatus = loadingText,
                    loadingProgress = if (forceRefresh) 0.1f else 0.5f,
                )
            try {
                val channels = repository.loadChannelsFromXtream(config, forceRefresh)
                _uiState.value =
                    _uiState.value.copy(
                        channels = channels,
                        filteredChannels = channels,
                        isLoading = false,
                        loadingStatus = "",
                        loadingProgress = 1.0f,
                        currentScreen = Screen.ChannelList,
                        loadingPlaylistId = null,
                    )
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = false,
                        loadingStatus = "",
                        loadingProgress = 0f,
                        error = "Failed to load channels from Xtream: ${e.message}",
                        loadingPlaylistId = null,
                    )
            }
        }
    }

    fun selectChannel(channel: Channel) {
        _uiState.value =
            _uiState.value.copy(
                orientationBeforeStream =
                    getApplication<Application>().resources.configuration.orientation,
                selectedChannel = channel,
                currentScreen = Screen.VideoPlayer,
            )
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

        filterJob =
            viewModelScope.launch {
                val filtered =
                    withContext(Dispatchers.Default) {
                        val groupFiltered =
                            if (group == "All") {
                                channels
                            } else {
                                channels.filter { it.group == group }
                            }
                        if (query.isBlank()) {
                            groupFiltered
                        } else {
                            FuzzySearch.search(query, groupFiltered, { it.name })
                        }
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
        parseXtreamFromM3U(url)?.let { (host, user, pass) ->
            validateXtream(host, user, pass)
        } ?: try {
            val channels = repository.loadChannelsFromUrl(url, forceRefresh = true)
            channels.isNotEmpty()
        } catch (_: Exception) {
            false
        }

    fun refreshCurrentPlaylist() {
        val activePlaylistId = _uiState.value.activePlaylistId
        val activePl = _uiState.value.savedPlaylists.find { it.id == activePlaylistId }
        if (activePl != null) {
            when (activePl.type) {
                "M3U" -> loadChannelsFromUrl(activePl.data, forceRefresh = true)
                "Xtream" ->
                    runCatching { gson.fromJson(activePl.data, XtreamConfig::class.java) }
                        .getOrNull()
                        ?.let { cfg -> loadChannelsFromXtream(cfg, forceRefresh = true) }
            }
        }
    }
}
