package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.IptvChannelEntity
import com.example.data.local.IptvPlaylistEntity
import com.example.data.local.WatchlistEntity
import com.example.data.model.ChannelHealth
import com.example.data.model.MediaFormat
import com.example.data.model.MetadataSource
import com.example.data.model.MovieDetail
import com.example.data.model.MovieItem
import com.example.data.model.PlaybackRequest
import com.example.data.model.inferMediaFormat
import com.example.data.repository.KinoRepository
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MovieCatalogMode(val label: String) {
    ARCHIVE("Dominio público"),
    CINEMETA("Cinemeta Meta"),
}

enum class LiveFilter(val label: String) {
    ALL("Todos"),
    FOOTBALL("Fútbol"),
    ONLINE("En línea"),
    FAVORITES("Favoritos"),
}

data class MoviesUiState(
    val mode: MovieCatalogMode = MovieCatalogMode.ARCHIVE,
    val selectedCategory: String = "feature_films",
    val query: String = "",
    val items: List<MovieItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

data class DetailUiState(
    val detail: MovieDetail? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

data class LiveUiState(
    val selectedPlaylistId: String? = null,
    val filter: LiveFilter = LiveFilter.ALL,
    val query: String = "",
    val isSyncing: Boolean = false,
    val isValidatingBatch: Boolean = false,
    val statusMessage: String? = null,
    val error: String? = null,
)

class MainViewModel(
    private val repository: KinoRepository,
) : ViewModel() {

    private val _moviesState = MutableStateFlow(MoviesUiState())
    val moviesState: StateFlow<MoviesUiState> = _moviesState.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _liveState = MutableStateFlow(LiveUiState())
    val liveState: StateFlow<LiveUiState> = _liveState.asStateFlow()

    private val _activePlayback = MutableStateFlow<PlaybackRequest?>(null)
    val activePlayback: StateFlow<PlaybackRequest?> = _activePlayback.asStateFlow()

    private val _usedStorageBytes = MutableStateFlow(0L)
    val usedStorageBytes: StateFlow<Long> = _usedStorageBytes.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val themeMode: StateFlow<ThemeMode> = repository.prefs.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    val personalNoticeDismissed: StateFlow<Boolean> = repository.prefs.personalNoticeDismissed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val watchlist: StateFlow<List<WatchlistEntity>> = repository.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<IptvPlaylistEntity>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val channels: StateFlow<List<IptvChannelEntity>> = repository.channels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var moviesJob: Job? = null
    private var detailJob: Job? = null
    private var syncJob: Job? = null
    private var batchValidateJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureDefaultPlaylists()
            refreshStorageStats()
        }
        loadMovies()
        viewModelScope.launch {
            // Auto-sync default sports playlist on first launch if no channels cached yet.
            kotlinx.coroutines.delay(400)
            if (channels.value.isEmpty()) {
                val sports = playlists.value.firstOrNull { it.id == "iptv_org_sports" }
                if (sports != null) {
                    syncPlaylist(sports, silent = true)
                }
            }
        }
        viewModelScope.launch {
            downloads.collect {
                refreshStorageStats()
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.prefs.setThemeMode(mode) }
    }

    fun dismissPersonalNotice() {
        viewModelScope.launch { repository.prefs.setPersonalNoticeDismissed(true) }
    }

    fun refreshStorageStats() {
        _usedStorageBytes.value = repository.getUsedStorageBytes()
    }

    // --- MOVIES ---
    fun setMovieMode(mode: MovieCatalogMode) {
        if (_moviesState.value.mode == mode && _moviesState.value.items.isNotEmpty()) return
        _moviesState.update { it.copy(mode = mode, error = null) }
        loadMovies()
    }

    fun setMovieCategory(category: String) {
        _moviesState.update { it.copy(selectedCategory = category, query = "", error = null) }
        loadMovies()
    }

    fun updateMovieQuery(query: String) {
        _moviesState.update { it.copy(query = query) }
    }

    fun searchArchiveForTitle(title: String) {
        _moviesState.update {
            it.copy(mode = MovieCatalogMode.ARCHIVE, query = title, error = null)
        }
        loadMovies()
    }

    fun loadMovies() {
        moviesJob?.cancel()
        val snapshot = _moviesState.value
        moviesJob = viewModelScope.launch {
            _moviesState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                when (snapshot.mode) {
                    MovieCatalogMode.ARCHIVE -> {
                        if (snapshot.query.isBlank()) {
                            repository.fetchArchiveMovies(snapshot.selectedCategory)
                        } else {
                            repository.searchArchiveMovies(snapshot.query)
                        }
                    }
                    MovieCatalogMode.CINEMETA -> {
                        if (snapshot.query.isBlank()) {
                            repository.fetchCinemetaCatalog()
                        } else {
                            repository.searchCinemetaMovies(snapshot.query)
                        }
                    }
                }
            }.onSuccess { list ->
                _moviesState.update { it.copy(items = list, isLoading = false, error = null) }
            }.onFailure { err ->
                _moviesState.update {
                    it.copy(
                        isLoading = false,
                        error = err.localizedMessage ?: "No se pudo consultar la fuente pública.",
                    )
                }
            }
        }
    }

    fun openMovieDetail(item: MovieItem) {
        detailJob?.cancel()
        _detailState.value = DetailUiState(detail = MovieDetail(item = item), isLoading = true)
        detailJob = viewModelScope.launch {
            runCatching { repository.fetchMovieDetail(item) }
                .onSuccess { detail ->
                    _detailState.value = DetailUiState(detail = detail, isLoading = false)
                }
                .onFailure { err ->
                    _detailState.value = DetailUiState(
                        detail = MovieDetail(item = item),
                        isLoading = false,
                        error = err.localizedMessage ?: "Error resolviendo metadatos/streams",
                    )
                }
        }
    }

    fun openMovieDetailFromWatchlist(entry: WatchlistEntity) {
        val source = runCatching { MetadataSource.valueOf(entry.source) }
            .getOrDefault(MetadataSource.ARCHIVE_ORG)
        val item = MovieItem(
            id = entry.id,
            title = entry.title,
            year = entry.subtitle.substringBefore(" •").takeIf { it.length == 4 }.orEmpty(),
            posterUrl = entry.posterUrl,
            backdropUrl = entry.posterUrl,
            source = source,
            hasDirectStream = entry.streamUrl != null,
        )
        openMovieDetail(item)
    }

    // --- IPTV ---
    fun selectPlaylist(playlistId: String?) {
        _liveState.update { it.copy(selectedPlaylistId = playlistId) }
    }

    fun setLiveFilter(filter: LiveFilter) {
        _liveState.update { it.copy(filter = filter) }
    }

    fun updateLiveQuery(query: String) {
        _liveState.update { it.copy(query = query) }
    }

    fun syncPlaylist(playlist: IptvPlaylistEntity, silent: Boolean = false) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _liveState.update { it.copy(isSyncing = true, error = null, statusMessage = "Sincronizando ${playlist.name}...") }
            val result = repository.syncPlaylist(playlist)
            result.onSuccess { count ->
                val msg = "$count canales cargados desde ${playlist.name}"
                _liveState.update { it.copy(isSyncing = false, statusMessage = msg, error = null) }
                if (!silent) emitSnackbar(msg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Error al descargar la lista M3U"
                _liveState.update { it.copy(isSyncing = false, error = msg, statusMessage = null) }
                if (!silent) emitSnackbar(msg)
            }
        }
    }

    fun addCustomPlaylist(name: String, url: String) {
        viewModelScope.launch {
            _liveState.update { it.copy(isSyncing = true, error = null) }
            val result = repository.addCustomPlaylist(name, url)
            result.onSuccess { count ->
                _liveState.update { it.copy(isSyncing = false, statusMessage = "Lista añadida ($count canales)") }
                emitSnackbar("Lista añadida: $count canales")
            }.onFailure { err ->
                _liveState.update { it.copy(isSyncing = false, error = err.localizedMessage) }
                emitSnackbar("Error: ${err.localizedMessage ?: "URL M3U no válida"}")
            }
        }
    }

    fun deletePlaylist(playlist: IptvPlaylistEntity) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist)
            if (_liveState.value.selectedPlaylistId == playlist.id) {
                _liveState.update { it.copy(selectedPlaylistId = null) }
            }
            emitSnackbar("Lista eliminada")
        }
    }

    fun validateSingleChannel(channel: IptvChannelEntity) {
        viewModelScope.launch {
            val online = repository.validateChannel(channel)
            emitSnackbar(if (online) "${channel.name}: en línea" else "${channel.name}: sin respuesta")
        }
    }

    fun validateVisibleChannels(visible: List<IptvChannelEntity>) {
        if (visible.isEmpty()) {
            emitSnackbar("No hay canales para validar")
            return
        }
        batchValidateJob?.cancel()
        batchValidateJob = viewModelScope.launch {
            _liveState.update { it.copy(isValidatingBatch = true, statusMessage = "Validando ${minOf(visible.size, 24)} canales...") }
            repository.validateChannelsBatch(visible)
            val onlineCount = channels.value.count { it.healthStatus == ChannelHealth.ONLINE.name }
            _liveState.update {
                it.copy(
                    isValidatingBatch = false,
                    statusMessage = "Validación lista • $onlineCount en línea",
                )
            }
            emitSnackbar("Validación completada ($onlineCount en línea)")
        }
    }

    fun resetHealthChecks() {
        viewModelScope.launch {
            repository.resetChannelHealthStatuses()
            emitSnackbar("Estados de canales reiniciados")
        }
    }

    // --- WATCHLIST / HISTORY ---
    fun toggleSaveMovie(item: MovieItem, currentlySaved: Boolean, preferredStreamUrl: String? = null) {
        viewModelScope.launch {
            repository.setWatchlistSaved(
                id = item.id,
                save = !currentlySaved,
                title = item.title,
                subtitle = listOfNotNull(item.year.takeIf { it.isNotBlank() }, item.source.label).joinToString(" • "),
                itemType = "MOVIE",
                source = item.source.name,
                posterUrl = item.posterUrl,
                streamUrl = preferredStreamUrl,
                mediaFormat = if (preferredStreamUrl != null) MediaFormat.MP4.name else MediaFormat.UNKNOWN.name,
            )
            emitSnackbar(if (!currentlySaved) "Guardado en Biblioteca" else "Eliminado de Biblioteca")
        }
    }

    fun toggleSaveChannel(channel: IptvChannelEntity, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.setWatchlistSaved(
                id = channel.id,
                save = !currentlySaved,
                title = channel.name,
                subtitle = listOfNotNull(channel.groupTitle, channel.country).joinToString(" • "),
                itemType = "CHANNEL",
                source = MetadataSource.CUSTOM_URL.name,
                posterUrl = channel.logoUrl,
                streamUrl = channel.streamUrl,
                mediaFormat = inferMediaFormat(channel.streamUrl).name,
            )
            emitSnackbar(if (!currentlySaved) "Canal añadido a Favoritos" else "Canal quitado de Favoritos")
        }
    }

    fun removeWatchlist(id: String) {
        viewModelScope.launch { repository.removeWatchlistItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            emitSnackbar("Historial borrado")
        }
    }

    // --- PLAYBACK ---
    fun playRequest(request: PlaybackRequest) {
        _activePlayback.value = request
        viewModelScope.launch {
            repository.recordPlayback(request)
        }
    }

    fun playCustomUrl(title: String, rawUrl: String, isLive: Boolean) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            emitSnackbar("Introduce una URL http:// o https:// válida")
            return
        }
        val fmt = inferMediaFormat(url)
        playRequest(
            PlaybackRequest(
                mediaId = "url:${url.hashCode()}",
                title = title.trim().ifBlank { "Stream directo" },
                subtitle = if (isLive) "En vivo • URL personalizada" else "URL directa",
                streamUrl = url,
                format = fmt,
                isLive = isLive,
                canDownload = !isLive,
                originLabel = "URL Directa",
            )
        )
    }

    fun clearPlayback() {
        _activePlayback.value = null
    }

    // --- DOWNLOADS ---
    fun startDownload(title: String, url: String, format: MediaFormat, posterUrl: String?) {
        repository.startDownload(title, url, format, posterUrl)
        emitSnackbar("Descarga iniciada: $title")
    }

    fun cancelDownload(id: String) {
        repository.cancelDownload(id)
        emitSnackbar("Descarga cancelada")
    }

    fun deleteDownload(entity: DownloadEntity) {
        viewModelScope.launch {
            repository.deleteDownload(entity)
            refreshStorageStats()
            emitSnackbar("Archivo eliminado")
        }
    }

    fun emitSnackbar(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    class Factory(private val repository: KinoRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
