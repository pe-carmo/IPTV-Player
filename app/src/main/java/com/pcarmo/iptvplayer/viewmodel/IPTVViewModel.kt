package com.pcarmo.iptvplayer.viewmodel

import android.app.Application
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.data.local.PlaylistEntity
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.PlaylistConfig
import com.pcarmo.iptvplayer.repository.IPTVRepository
import com.pcarmo.iptvplayer.util.FuzzySearch
import kotlinx.coroutines.CancellationException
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
    private var filterJob: Job? = null
    private var syncJob: Job? = null

    private val _uiState = MutableStateFlow(IPTVUiState())
    val uiState: StateFlow<IPTVUiState> = _uiState.asStateFlow()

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
                _uiState.value =
                    _uiState.value.copy(
                        activePlaylistId = active?.id,
                    )
            }
        }

        viewModelScope.launch {
            try {
                repository.migrateLegacyPlaylistsIfNeeded()
                val active = repository.getActivePlaylist()
                if (_uiState.value.channels.isEmpty() && active != null) {
                    syncPlaylist(active.id, forceRefresh = false)
                }
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
                        error = "Failed to initialize playlists: ${e.message}",
                    )
            }
        }
    }

    fun navigateToSavedPlaylists() {
        _uiState.value =
            _uiState.value.copy(
                currentScreen = Screen.SavedPlaylists,
                error = null,
            )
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

        val trimmedUrl = url.trim()
        val entity =
            PlaylistEntity(
                id = trimmedUrl,
                displayName = name.ifBlank { "M3U" },
                type = PlaylistEntity.TYPE_M3U,
                urlOrHost = trimmedUrl,
            )
        saveAndActivatePlaylist(entity, forceRefresh = true)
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
        _uiState.value =
            _uiState.value.copy(
                activePlaylistId = id,
                loadingPlaylistId = id,
                channels = emptyList(),
                filteredChannels = emptyList(),
                selectedCategory = null,
                selectedGroup = "All",
                searchQuery = "",
                error = null,
            )
        syncPlaylist(id, forceRefresh = forceRefresh)
    }

    fun removePlaylist(id: String) {
        viewModelScope.launch {
            repository.removePlaylist(id)
            if (_uiState.value.activePlaylistId == id) {
                syncJob?.cancel()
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
        }
    }

    private fun syncPlaylist(
        playlistId: String,
        forceRefresh: Boolean,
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
                    val channels = repository.syncPlaylist(playlistId, forceRefresh = forceRefresh)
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
                    if (_uiState.value.selectedCategory != null || _uiState.value.searchQuery.isNotBlank()) {
                        filterChannels()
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
        _uiState.value =
            _uiState.value.copy(
                orientationBeforeStream =
                    getApplication<Application>().resources.configuration.orientation,
                selectedChannel = channel,
                currentScreen = Screen.VideoPlayer,
            )
        if (channel.dbId > 0L) {
            viewModelScope.launch {
                repository.recordChannelWatched(channel.dbId)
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
        } ?: repository.validateM3U(url)

    fun refreshCurrentPlaylist() {
        val activePlaylistId = _uiState.value.activePlaylistId ?: return
        syncPlaylist(activePlaylistId, forceRefresh = true)
    }
}
