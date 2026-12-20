package com.example.tuneflow.ui

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.tuneflow.data.AccountPlaylistItem
import com.example.tuneflow.data.MusicRepository
import com.example.tuneflow.model.TrackItem
import com.example.tuneflow.player.MusicPlayerManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private data class FeaturedPlaylist(
    val title: String,
    val subtitle: String,
    val query: String,
    val coverUrl: String,
    val accentColor: Color
)

private data class SpeedDialItem(
    val title: String,
    val query: String,
    val coverUrl: String,
    val bgColor: Color
)

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { MusicRepository(context.applicationContext) }
    val prefs = remember { context.getSharedPreferences("tuneflow_auth", Context.MODE_PRIVATE) }

    val moods = listOf("Podcasts", "Energize", "Relax", "Feel good", "Romance", "Sad", "Sleep")
    val searchMoods = listOf("Relax", "Sleep", "Romance", "Sad", "Energize")

    val speedDialItems = remember {
        listOf(
            SpeedDialItem("The Short List", "top hits song", "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", Color(0xFFE53935)),
            SpeedDialItem("'00s Dance", "2000s dance song", "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg", Color(0xFF8E24AA)),
            SpeedDialItem("Hits Unplugged", "acoustic hits song", "https://i.ytimg.com/vi/3JZ_D3ELwOQ/hqdefault.jpg", Color(0xFF6D4C41)),
            SpeedDialItem("Noise Riot: ...", "rock hits song", "https://i.ytimg.com/vi/21X5lGlDOfg/hqdefault.jpg", Color(0xFF37474F)),
            SpeedDialItem("The Hit List", "viral hits song", "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg", Color(0xFF00897B)),
            SpeedDialItem("Say No More", "chill songs", "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", Color(0xFF1E88E5))
        )
    }

    val featuredPlaylists = remember {
        listOf(
            FeaturedPlaylist(
                title = "Bollywood Hits",
                subtitle = "Top Hindi & Romantic Mix",
                query = "bollywood hits song video",
                coverUrl = "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
                accentColor = Color(0xFF4A233A)
            ),
            FeaturedPlaylist(
                title = "New Music & Videos",
                subtitle = "Fresh Releases & Official Videos",
                query = "new song video official",
                coverUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                accentColor = Color(0xFF233A4A)
            ),
            FeaturedPlaylist(
                title = "Chill & Acoustic",
                subtitle = "Smooth Vibes for Late Night",
                query = "chill acoustic song",
                coverUrl = "https://i.ytimg.com/vi/3JZ_D3ELwOQ/hqdefault.jpg",
                accentColor = Color(0xFF2B3E28)
            )
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedMood by remember { mutableStateOf("Romance") }
    var searchQuery by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var savedTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var accountLibraryTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var accountPlaylists by remember { mutableStateOf<List<AccountPlaylistItem>>(emptyList()) }
    var isSyncingLibrary by remember { mutableStateOf(false) }
    var selectedLibraryFilter by remember { mutableStateOf("Tracks") }
    var isLibraryGridView by remember { mutableStateOf(true) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    var showAddPlaylistChooser by remember { mutableStateOf(false) }
    var showAddLinkDialog by remember { mutableStateOf(false) }
    var playlistLinkInput by remember { mutableStateOf("") }

    var openedPlaylist by remember { mutableStateOf<AccountPlaylistItem?>(null) }
    var openedPlaylistTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var isLoadingPlaylistTracks by remember { mutableStateOf(false) }

    var customPlaylists by remember { mutableStateOf(loadCustomPlaylists(prefs)) }
    LaunchedEffect(customPlaylists) {
        saveCustomPlaylists(prefs, customPlaylists)
    }

    var currentTrack by remember { mutableStateOf<TrackItem?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isResolvingAudio by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var skipGuardTrackId by remember { mutableStateOf<String?>(null) }

    var showProfilePopup by remember { mutableStateOf(false) }
    var showGmailSignInDialog by remember { mutableStateOf(false) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var manualTokenInput by remember { mutableStateOf("") }
    var signedInAccountLabel by remember {
        mutableStateOf(prefs.getString("account_label", null))
    }
    var savedAvatarUrl by remember {
        mutableStateOf(prefs.getString("account_avatar", "").orEmpty())
    }
    var savedSessionCookie by remember {
        mutableStateOf(prefs.getString("session_cookie", "").orEmpty())
    }

    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var isSongMode by remember { mutableStateOf(true) }
    var isLiked by remember { mutableStateOf(false) }
    var isDisliked by remember { mutableStateOf(false) }

    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragSliderPosition by remember { mutableFloatStateOf(0f) }

    val isCurrentSaved = currentTrack != null && (
        savedTracks.any { it.id == currentTrack?.id } ||
            accountLibraryTracks.any { it.id == currentTrack?.id }
        )
    val showAudioLoading = isResolvingAudio || MusicPlayerManager.isBuffering
    val isSignedIn = !signedInAccountLabel.isNullOrBlank() || savedSessionCookie.isNotBlank()

    val combinedLibrarySongs = remember(savedTracks, accountLibraryTracks) {
        (accountLibraryTracks + savedTracks).distinctBy { it.id }
    }

    fun isValidUserAvatar(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.isBlank() || lower.contains("ytimg.com") || lower.contains("ggpht.com/p/")) return false
        return lower.contains("googleusercontent.com/a/") ||
            lower.contains("googleusercontent.com/a-/") ||
            lower.contains("yt3.ggpht.com/a/") ||
            lower.contains("yt3.ggpht.com/a-/") ||
            lower.contains("lh3.googleusercontent.com/a")
    }

    suspend fun syncAccountLibrary(cookieToUse: String) {
        if (cookieToUse.isBlank()) {
            accountLibraryTracks = emptyList()
            accountPlaylists = emptyList()
            return
        }
        isSyncingLibrary = true
        val profileInfo = repository.getAccountProfileAndLibrary(cookieToUse)
        if (profileInfo.name.isNotBlank()) {
            signedInAccountLabel = profileInfo.name
            prefs.edit().putString("account_label", profileInfo.name).apply()
        }
        if (isValidUserAvatar(profileInfo.avatarUrl)) {
            savedAvatarUrl = profileInfo.avatarUrl
            prefs.edit().putString("account_avatar", profileInfo.avatarUrl).apply()
        }
        accountLibraryTracks = profileInfo.likedTracks
        accountPlaylists = profileInfo.playlists
        if (profileInfo.likedTracks.isNotEmpty() && savedTracks.isEmpty()) {
            savedTracks = profileInfo.likedTracks
        }
        isSyncingLibrary = false
    }

    LaunchedEffect(Unit) {
        MusicPlayerManager.initialize(context)
        if (!isValidUserAvatar(savedAvatarUrl)) {
            savedAvatarUrl = ""
            prefs.edit().remove("account_avatar").apply()
        }
        isLoading = true
        tracks = repository.getTracks("Romance", "")
        currentTrack = tracks.firstOrNull()
        isLoading = false
        if (savedSessionCookie.isNotBlank()) {
            syncAccountLibrary(savedSessionCookie)
        }
    }

    LaunchedEffect(MusicPlayerManager.isPlaying, currentTrack) {
        while (true) {
            MusicPlayerManager.syncProgress()
            delay(350L)
        }
    }

    LaunchedEffect(searchQuery) {
        if (selectedTab == 1 && searchQuery.isNotBlank()) {
            delay(350L)
            isLoading = true
            tracks = repository.searchTracksOrDefault(selectedMood, searchQuery)
            isLoading = false
        }
    }

    fun saveAccountAndToken(
        rawInput: String?,
        explicitCookie: String? = null,
        explicitAvatar: String? = null
    ) {
        if (rawInput.isNullOrBlank() && explicitCookie.isNullOrBlank()) {
            signedInAccountLabel = null
            savedAvatarUrl = ""
            savedSessionCookie = ""
            accountLibraryTracks = emptyList()
            accountPlaylists = emptyList()
            prefs.edit()
                .remove("account_label")
                .remove("account_avatar")
                .remove("session_cookie")
                .apply()
            return
        }

        val trimmed = rawInput?.trim().orEmpty()
        val looksLikeCookie = trimmed.contains("SAPISID=") ||
            trimmed.contains("__Secure-3PAPISID=") ||
            trimmed.contains("SID=") ||
            (trimmed.contains("=") && trimmed.contains(";"))

        val label = when {
            !trimmed.isBlank() && !looksLikeCookie -> trimmed
            !signedInAccountLabel.isNullOrBlank() -> signedInAccountLabel!!
            else -> "Google Account"
        }

        val cookieToStore = when {
            !explicitCookie.isNullOrBlank() -> explicitCookie
            looksLikeCookie -> trimmed
            else -> savedSessionCookie
        }

        if (!explicitAvatar.isNullOrBlank() && isValidUserAvatar(explicitAvatar)) {
            savedAvatarUrl = explicitAvatar
        }

        signedInAccountLabel = label
        savedSessionCookie = cookieToStore

        prefs.edit()
            .putString("account_label", label)
            .putString("account_avatar", savedAvatarUrl)
            .putString("session_cookie", cookieToStore)
            .apply()

        if (cookieToStore.isNotBlank()) {
            scope.launch {
                syncAccountLibrary(cookieToStore)
                statusMessage = "Synced ${accountPlaylists.size} playlists & ${accountLibraryTracks.size} songs"
            }
        } else {
            statusMessage = "Connected: $label"
        }
    }

    fun playNextTrack() {
        if (tracks.isEmpty()) return
        val currentIndex = tracks.indexOfFirst { it.id == currentTrack?.id }
        val nextTrack = if (MusicPlayerManager.shuffleEnabled && tracks.size > 1) {
            tracks.filter { it.id != currentTrack?.id }.random()
        } else if (currentIndex in 0 until tracks.lastIndex) {
            tracks[currentIndex + 1]
        } else {
            tracks.first()
        }
        playTrack(nextTrack)
    }

    fun playTrack(track: TrackItem) {
        playJob?.cancel()
        currentTrack = track
        isLiked = false
        isDisliked = false
        statusMessage = null
        isResolvingAudio = true

        playJob = scope.launch {
            val streamUrl = repository.getStreamUri(track.id)
            if (!streamUrl.isNullOrBlank()) {
                skipGuardTrackId = null
                MusicPlayerManager.playUrl(context, streamUrl)
            } else {
                statusMessage = "এই গানটি পাওয়া যায়নি, পরের গান চালানো হচ্ছে..."
                isResolvingAudio = false
                if (tracks.size > 1 && skipGuardTrackId != track.id) {
                    skipGuardTrackId = track.id
                    delay(300)
                    playNextTrack()
                }
            }
            isResolvingAudio = false
        }
    }

    fun openPlaylistDetail(
        playlist: AccountPlaylistItem,
        allLibrarySongs: List<TrackItem>,
        forceRefresh: Boolean = false
    ) {
        openedPlaylist = playlist

        if (playlist.id == "pl_liked") {
            openedPlaylistTracks = allLibrarySongs
            isLoadingPlaylistTracks = false
            return
        }
        if (playlist.browseId.isBlank()) {
            openedPlaylistTracks = allLibrarySongs
            isLoadingPlaylistTracks = false
            return
        }

        if (!forceRefresh) {
            val memCached = repository.getCachedPlaylistTracksMem(playlist.browseId)
            if (memCached != null && memCached.isNotEmpty()) {
                openedPlaylistTracks = memCached
                isLoadingPlaylistTracks = false
                return
            }
        }

        openedPlaylistTracks = emptyList()
        isLoadingPlaylistTracks = true

        scope.launch {
            val fetched = repository.getPlaylistTracks(
                playlist.browseId,
                savedSessionCookie,
                forceRefresh
            )
            openedPlaylistTracks = fetched
            isLoadingPlaylistTracks = false
        }
    }

    fun addPlaylistByLink(rawLink: String) {
        val id = repository.extractPlaylistIdFromUrl(rawLink)
        if (id.isNullOrBlank()) {
            statusMessage = "Invalid playlist link — try music.youtube.com/playlist?list=..."
            return
        }

        if (customPlaylists.any { it.browseId == id } ||
            accountPlaylists.any { it.browseId == id }
        ) {
            statusMessage = "এই playlist আগেই library-তে আছে"
            return
        }

        statusMessage = "Loading playlist from link..."

        scope.launch {
            val added = repository.addPlaylistFromId(id, savedSessionCookie)
            if (added == null) {
                statusMessage = "Playlist load হয়নি। Private হলে আগে sign in করো।"
                return@launch
            }
            customPlaylists = customPlaylists + added
            statusMessage = "Added: ${added.title} (${added.trackCount} tracks)"
            selectedTab = 2
        }
    }

    fun toggleSaveCurrentTrack() {
        val track = currentTrack ?: return
        savedTracks = if (savedTracks.any { it.id == track.id }) {
            savedTracks.filterNot { it.id == track.id }
        } else {
            listOf(track) + savedTracks
        }
    }

    fun playPreviousTrack() {
        if (tracks.isEmpty()) return
        if (MusicPlayerManager.currentPositionMs > 4000L) {
            MusicPlayerManager.seekTo(0L)
            return
        }
        val currentIndex = tracks.indexOfFirst { it.id == currentTrack?.id }
        val prevTrack = if (currentIndex > 0) {
            tracks[currentIndex - 1]
        } else {
            tracks.last()
        }
        playTrack(prevTrack)
    }

    LaunchedEffect(tracks, currentTrack, MusicPlayerManager.repeatModeState, MusicPlayerManager.shuffleEnabled) {
        MusicPlayerManager.onTrackEnded = {
            if (MusicPlayerManager.repeatModeState == 1 || MusicPlayerManager.shuffleEnabled || tracks.size > 1) {
                playNextTrack()
            }
        }
        MusicPlayerManager.onPlaybackError = { msg ->
            statusMessage = "Playback error ($msg) — পরের গান চালানো হচ্ছে"
            if (tracks.size > 1 && skipGuardTrackId != currentTrack?.id) {
                skipGuardTrackId = currentTrack?.id
                playNextTrack()
            }
        }
    }

    if (openedPlaylist != null) {
        BackHandler { openedPlaylist = null }
    } else if (showProfilePopup) {
        BackHandler { showProfilePopup = false }
    } else if (isPlayerExpanded) {
        BackHandler {
            if (showQueueSheet) showQueueSheet = false else isPlayerExpanded = false
        }
    }

    val isHomeTab = selectedTab == 0
    val rootBg = if (isHomeTab) {
        Brush.verticalGradient(listOf(Color(0xFFFFF6F6), Color(0xFFFFF0F0), Color(0xFFFFF8F8)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF1A232B), Color(0xFF0E1116), Color(0xFF090A0D)))
    }
    val headerTextColor = if (isHomeTab) Color(0xFF3B0A0A) else Color.White
    val headerSubColor = if (isHomeTab) Color(0xFFB3261E) else Color(0xFF9EA5B2)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    when (selectedTab) {
                        0 -> {
                            Text(
                                text = "Home",
                                color = headerTextColor,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "(update pending)",
                                color = headerSubColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        1 -> {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF0033)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Music",
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        else -> {
                            Text(
                                text = "Library",
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedTab == 2) {
                        IconButton(
                            onClick = {
                                if (savedSessionCookie.isNotBlank()) {
                                    scope.launch { syncAccountLibrary(savedSessionCookie) }
                                } else {
                                    showGmailSignInDialog = true
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = "Sync",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    } else if (isHomeTab) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "History",
                            tint = Color(0xFF7B3F3F),
                            modifier = Modifier.size(24.dp)
                        )
                        Icon(
                            imageVector = Icons.Default.Group,
                            contentDescription = "Friends",
                            tint = Color(0xFF7B3F3F),
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Notifications",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isHomeTab) Color(0xFFF8D7DA) else if (isSignedIn) Color(0xFFB3261E) else Color(0xFF232832))
                            .border(
                                width = 1.5.dp,
                                color = if (isHomeTab) Color(0xFFD88A8A) else if (isSignedIn) Color(0xFFFF8A9B) else Color(0xFF5A6270),
                                shape = CircleShape
                            )
                            .clickable { showProfilePopup = true },
                        contentAlignment = Alignment.Center
                    ) {
                        if (savedAvatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(savedAvatarUrl)
                                    .size(Size.ORIGINAL)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = "Account",
                                contentScale = ContentScale.Crop,
                                onError = { savedAvatarUrl = "" },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = "Account",
                                tint = if (isHomeTab) Color(0xFF7B3F3F) else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // Search Box (Fixed height/placeholder alignment)
            if (selectedTab == 1) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    placeholder = {
                        Text(
                            text = "Search songs...",
                            color = Color(0xFF9AA0AC),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF9AA0AC),
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = Color(0xFF9AA0AC),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 15.sp, color = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0xFF171B22),
                        unfocusedContainerColor = Color(0xFF171B22),
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color(0xFF2B313C)
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Mood Chips
            if (selectedTab != 2) {
                val chipList = if (selectedTab == 0) moods else searchMoods
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(chipList) { mood ->
                        val active = mood == selectedMood
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    selectedMood = mood
                                    searchQuery = ""
                                    scope.launch {
                                        isLoading = true
                                        val queryTerm = if (mood == "Podcasts") "podcast music" else "$mood music"
                                        tracks = repository.getTracks(mood, queryTerm)
                                        isLoading = false
                                    }
                                },
                            color = when {
                                selectedTab == 0 && active -> Color.White
                                selectedTab == 0 -> Color(0xFFFCE4E4)
                                active -> Color.White
                                else -> Color(0xFF232832).copy(alpha = 0.85f)
                            },
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = mood,
                                color = when {
                                    selectedTab == 0 -> Color(0xFF3B0A0A)
                                    active -> Color.Black
                                    else -> Color.White
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    color = Color(0xFFFF8A9B),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // TAB CONTENT
            if (selectedTab == 2) {
                val mergedPlaylists = remember(customPlaylists, accountPlaylists) {
                    val allPlaylists = customPlaylists + accountPlaylists
                    allPlaylists.distinctBy {
                        if (it.title.contains("Liked Music", ignoreCase = true)) "Liked Music_Fixed"
                        else if (it.browseId.isNotBlank()) it.browseId
                        else it.title
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 165.dp)
                    ) {
                        item {
                            val libraryFilters = listOf("Tracks", "Playlists", "Artists", "Albums")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(libraryFilters) { filter ->
                                    val active = selectedLibraryFilter == filter
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedLibraryFilter = filter },
                                        color = if (active) Color(0xFFEDD6D6) else Color(0xFF232832),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = filter,
                                            color = if (active) Color(0xFF2B1114) else Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        if (!isSignedIn) {
                            item {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showGmailSignInDialog = true },
                                    color = Color(0xFF28191D),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Outlined.AccountCircle,
                                            contentDescription = null,
                                            tint = Color(0xFFFF8A9B),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Sign in with Gmail / YouTube Music",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "Tap to load playlists & liked songs",
                                                color = Color(0xFFCBB2B5),
                                                fontSize = 12.sp
                                            )
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.White)
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Playlists (${mergedPlaylists.size})",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSyncingLibrary) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        items(mergedPlaylists) { playlist ->
                            val countText = if (playlist.id == "pl_liked") {
                                "Auto playlist • ${combinedLibrarySongs.size} tracks"
                            } else if (playlist.trackCount > 0) {
                                "${playlist.trackCount} tracks • ${playlist.subtitle}"
                            } else playlist.subtitle

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openPlaylistDetail(playlist, combinedLibrarySongs) }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (playlist.coverUrl.isBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFFAB47BC), Color(0xFFEC407A))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.ThumbUp,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                } else {
                                    SharpTrackArtwork(
                                        url = playlist.coverUrl,
                                        videoId = null,
                                        contentDescription = playlist.title,
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.title,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = countText,
                                        color = Color(0xFFB0B7C3),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = "Open",
                                    tint = Color(0xFFD0D6E0)
                                )
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Your Library Songs (${combinedLibrarySongs.size})",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }

                        if (combinedLibrarySongs.isEmpty()) {
                            item {
                                Text(
                                    text = "No synced songs yet.",
                                    color = Color(0xFF9AA0AC),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        } else {
                            items(combinedLibrarySongs) { track ->
                                val isCurrent = track.id == currentTrack?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            tracks = combinedLibrarySongs
                                            playTrack(track)
                                        }
                                        .background(if (isCurrent) Color.White.copy(alpha = 0.06f) else Color.Transparent)
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SharpTrackArtwork(
                                        url = track.thumbnailUrl,
                                        videoId = track.id,
                                        contentDescription = track.title,
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = track.artist,
                                            color = Color(0xFFB0B7C3),
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { playTrack(track) }) {
                                        Icon(
                                            Icons.Default.MoreVert,
                                            contentDescription = "Play",
                                            tint = Color(0xFFD0D6E0)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Add Playlist FAB
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 148.dp)
                            .clip(CircleShape)
                            .clickable { showAddPlaylistChooser = true },
                        color = Color(0xFFF3ECEC),
                        shape = CircleShape,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "New Playlist",
                                tint = Color(0xFF14181F),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "New",
                                color = Color(0xFF14181F),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else if (isLoading) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = if (isHomeTab) Color(0xFFB3261E) else Color.White,
                        strokeWidth = 3.dp
                    )
                }
            } else if (isHomeTab) {
                // HOME TAB — same-to-same like screenshot 3
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 175.dp)
                    ) {
                        // Wrapped Banner
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color(0xFFFF6E5A))
                                    .clickable {
                                        scope.launch {
                                            isLoading = true
                                            tracks = repository.getTracks(selectedMood, "top music hits")
                                            isLoading = false
                                        }
                                    }
                                    .padding(18.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFB388FF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "26",
                                            color = Color.Black,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Your 2026\nWrapped is...",
                                            color = Color.Black,
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 24.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "See your year in music and share it.",
                                            color = Color(0xFF2B1111),
                                            fontSize = 13.sp
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }

                        // Speed dial header
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Speed dial",
                                    color = Color(0xFF5B1A1A),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFC62828)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // 3x2 Grid of Speed Dial cards
                        items(speedDialItems.chunked(3)) { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { item ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(118.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(item.bgColor)
                                            .clickable {
                                                scope.launch {
                                                    isLoading = true
                                                    tracks = repository.getTracks(selectedMood, item.query)
                                                    isLoading = false
                                                    selectedTab = 1
                                                }
                                            }
                                    ) {
                                        SharpTrackArtwork(
                                            url = item.coverUrl,
                                            videoId = null,
                                            contentDescription = item.title,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Transparent,
                                                            Color.Black.copy(alpha = 0.78f)
                                                        )
                                                    )
                                                )
                                        )
                                        Text(
                                            text = item.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(10.dp)
                                        )
                                    }
                                }
                                if (rowItems.size < 3) {
                                    repeat(3 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // Song mixes on Home
                        item {
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Song mixes",
                                    color = Color(0xFF5B1A1A),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            tracks.firstOrNull()?.let { playTrack(it) }
                                        },
                                    color = Color(0xFFC62828),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "Play all",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        items(tracks.take(5)) { track ->
                            val isCurrent = track.id == currentTrack?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCurrent) Color(0xFFFFE0E0) else Color(0xFFFFF9F9))
                                    .clickable { playTrack(track) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SharpTrackArtwork(
                                    url = track.thumbnailUrl,
                                    videoId = track.id,
                                    contentDescription = track.title,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = Color(0xFF2B0D0D),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        color = Color(0xFF7B4B4B),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCurrent && showAudioLoading) {
                                    CircularProgressIndicator(
                                        color = Color(0xFFC62828),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.PlayCircle,
                                        contentDescription = "Play",
                                        tint = Color(0xFFC62828),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        // Featured playlists
                        item {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Featured playlists for you",
                                color = Color(0xFF5B1A1A),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(featuredPlaylists) { playlist ->
                                    Column(
                                        modifier = Modifier
                                            .width(165.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color.White)
                                            .clickable {
                                                scope.launch {
                                                    isLoading = true
                                                    tracks = repository.searchTracksOrDefault(selectedMood, playlist.query)
                                                    isLoading = false
                                                    selectedTab = 1
                                                }
                                            }
                                            .padding(8.dp)
                                    ) {
                                        SharpTrackArtwork(
                                            url = playlist.coverUrl,
                                            videoId = null,
                                            contentDescription = playlist.title,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = playlist.title,
                                            color = Color(0xFF2B0D0D),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = playlist.subtitle,
                                            color = Color(0xFF7B4B4B),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Floating coral buttons on bottom right (like screenshot 3)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 152.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFFF6E5A))
                                .clickable { selectedTab = 1 },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PhotoCamera,
                                contentDescription = "Search",
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFFF6E5A))
                                .clickable {
                                    MusicPlayerManager.toggleShuffle()
                                    playNextTrack()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            } else {
                // SEARCH TAB (Dark list like screenshot 2)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 160.dp)
                ) {
                    if (selectedTab == 3) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                color = Color(0xFF1A202A),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        "TuneFlow High-Bitrate Stream",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "All songs auto-fallback enabled",
                                        color = Color(0xFFA6AEBC),
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }

                    items(tracks) { track ->
                        val isCurrent = track.id == currentTrack?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { playTrack(track) }
                                .background(if (isCurrent) Color.White.copy(alpha = 0.06f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SharpTrackArtwork(
                                url = track.thumbnailUrl,
                                videoId = track.id,
                                contentDescription = track.title,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    color = Color(0xFFB0B7C3),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCurrent && showAudioLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                IconButton(onClick = { playTrack(track) }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Play",
                                        tint = Color(0xFFD0D6E0)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pill Floating Mini-Player (like screenshot 3)
        if (currentTrack != null && !isPlayerExpanded) {
            val track = currentTrack!!
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 68.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(Color(0xFFFF7567))
                    .clickable { isPlayerExpanded = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                ) {
                    SharpTrackArtwork(
                        url = track.thumbnailUrl,
                        videoId = track.id,
                        contentDescription = track.title,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "30M",
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color(0xFF1D0808),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (showAudioLoading) "Loading..." else track.artist,
                        color = Color(0xFF4A1515),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { playPreviousTrack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            contentDescription = "Prev",
                            tint = Color(0xFF8B1E1E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFB71C1C))
                            .clickable {
                                if (MusicPlayerManager.durationMs == 0L && !MusicPlayerManager.isPlaying) {
                                    playTrack(track)
                                } else {
                                    MusicPlayerManager.togglePlayPause()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (showAudioLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (MusicPlayerManager.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { playNextTrack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = Color(0xFF8B1E1E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Bottom Navigation Bar — Only 3 tabs (Upgrade removed)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(if (isHomeTab) Color(0xFFFFF4F4) else Color(0xFF13151A))
                .padding(top = 6.dp, bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    label = "Home",
                    selected = selectedTab == 0,
                    icon = if (selectedTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                    lightTheme = isHomeTab,
                    onClick = { selectedTab = 0 }
                )
                BottomNavItem(
                    label = "Search",
                    selected = selectedTab == 1,
                    icon = Icons.Default.Search,
                    lightTheme = isHomeTab,
                    onClick = { selectedTab = 1 }
                )
                BottomNavItem(
                    label = "Library",
                    selected = selectedTab == 2,
                    icon = if (selectedTab == 2) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    lightTheme = isHomeTab,
                    onClick = { selectedTab = 2 }
                )
            }
        }

        // Playlist Detail Overlay
        AnimatedVisibility(
            visible = openedPlaylist != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            openedPlaylist?.let { playlist ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0E1116))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { openedPlaylist = null }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.title,
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${openedPlaylistTracks.size} tracks",
                                    color = Color(0xFFB0B7C3),
                                    fontSize = 12.sp
                                )
                            }
                            if (playlist.browseId.isNotBlank() && playlist.id != "pl_liked") {
                                IconButton(onClick = {
                                    openPlaylistDetail(playlist, combinedLibrarySongs, forceRefresh = true)
                                }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                                }
                            }
                            if (openedPlaylistTracks.isNotEmpty()) {
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            tracks = openedPlaylistTracks
                                            playTrack(openedPlaylistTracks.first())
                                            openedPlaylist = null
                                        },
                                    color = Color(0xFFFF0033),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "Play all",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        if (isLoadingPlaylistTracks) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        } else if (openedPlaylistTracks.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No tracks found inside this playlist.", color = Color(0xFF9AA0AC), fontSize = 14.sp)
                            }
                        } else {
                            val playlistListState = rememberLazyListState()
                            val activeTrackIdx = openedPlaylistTracks.indexOfFirst { it.id == currentTrack?.id }
                            LaunchedEffect(openedPlaylist?.id, openedPlaylistTracks.size, currentTrack?.id) {
                                if (activeTrackIdx > 0) {
                                    playlistListState.scrollToItem((activeTrackIdx - 1).coerceAtLeast(0))
                                }
                            }

                            LazyColumn(
                                state = playlistListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 120.dp)
                            ) {
                                items(openedPlaylistTracks) { track ->
                                    val active = track.id == currentTrack?.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                tracks = openedPlaylistTracks
                                                playTrack(track)
                                                openedPlaylist = null
                                            }
                                            .background(if (active) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SharpTrackArtwork(
                                            url = track.thumbnailUrl,
                                            videoId = track.id,
                                            contentDescription = track.title,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = if (active) Color(0xFFFF6B84) else Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = track.artist,
                                                color = Color(0xFFB0B7C3),
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Profile popup
        AnimatedVisibility(
            visible = showProfilePopup,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable { showProfilePopup = false }
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 16.dp)
                        .clickable(enabled = false) {},
                    color = Color(0xFFF6ECEC),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .clickable {
                                    showProfilePopup = false
                                    showGmailSignInDialog = true
                                },
                            color = Color(0xFFEDD6D6),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFB3261E)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (savedAvatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(savedAvatarUrl)
                                                .size(Size.ORIGINAL)
                                                .crossfade(false)
                                                .build(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            onError = { savedAvatarUrl = "" },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.AccountCircle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isSignedIn) signedInAccountLabel ?: "Signed in" else "Sign in with Gmail",
                                        color = Color(0xFF1D1B1B),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (isSignedIn) {
                                        Text(
                                            text = "Connected Account",
                                            color = Color(0xFF5C4B4B),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    if (isSignedIn) {
                                        saveAccountAndToken(null)
                                        showProfilePopup = false
                                    } else {
                                        showProfilePopup = false
                                        showTokenDialog = true
                                    }
                                },
                            color = Color(0xFFF2E2E2),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isSignedIn) Icons.Default.Logout else Icons.Default.Key,
                                    contentDescription = null,
                                    tint = Color(0xFF3A2F2F),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = if (isSignedIn) "Sign out" else "Log in with token",
                                    color = Color(0xFF262222),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        PopupMenuRow(
                            icon = Icons.Default.QueryStats,
                            label = "Statistics",
                            onClick = {
                                showProfilePopup = false
                                statusMessage = "Playlists: ${accountPlaylists.size} • Songs: ${combinedLibrarySongs.size}"
                            }
                        )
                    }
                }
            }
        }

        if (showGmailSignInDialog) {
            GmailSignInWebDialog(
                onDismiss = { showGmailSignInDialog = false },
                onAccountDetected = { accountInfo, capturedCookie, capturedAvatar ->
                    saveAccountAndToken(accountInfo, capturedCookie, capturedAvatar)
                    showGmailSignInDialog = false
                }
            )
        }

        if (showTokenDialog) {
            AlertDialog(
                onDismissRequest = { showTokenDialog = false },
                containerColor = Color(0xFF1C2029),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E0),
                title = { Text("Paste Cookie / Token", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("music.youtube.com থেকে কপি করা Cookie বা Gmail দিন:", fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = manualTokenInput,
                            onValueChange = { manualTokenInput = it },
                            placeholder = { Text("SAPISID=... বা example@gmail.com", color = Color(0xFF7D8594)) },
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color(0xFF3A414E)
                            )
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (manualTokenInput.isNotBlank()) {
                                saveAccountAndToken(manualTokenInput)
                                manualTokenInput = ""
                                selectedTab = 2
                            }
                            showTokenDialog = false
                        }
                    ) {
                        Text("Save & Sync", color = Color(0xFFFF6B84), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTokenDialog = false }) {
                        Text("Cancel", color = Color(0xFFB0B7C3))
                    }
                }
            )
        }

        if (showAddPlaylistChooser) {
            AlertDialog(
                onDismissRequest = { showAddPlaylistChooser = false },
                containerColor = Color(0xFF1C2029),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E0),
                title = { Text("Add Playlist", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showAddPlaylistChooser = false
                                    showCreatePlaylistDialog = true
                                },
                            color = Color(0xFF262C38),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Create new playlist", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("Empty playlist with your own name", color = Color(0xFF9AA0AC), fontSize = 12.sp)
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showAddPlaylistChooser = false
                                    showAddLinkDialog = true
                                },
                            color = Color(0xFF262C38),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Add from link", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("Paste a YouTube / YouTube Music playlist link", color = Color(0xFF9AA0AC), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showAddPlaylistChooser = false }) {
                        Text("Cancel", color = Color(0xFFB0B7C3))
                    }
                }
            )
        }

        if (showAddLinkDialog) {
            AlertDialog(
                onDismissRequest = {
                    showAddLinkDialog = false
                    playlistLinkInput = ""
                },
                containerColor = Color(0xFF1C2029),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E0),
                title = { Text("Add Playlist from Link", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("YouTube / YouTube Music থেকে প্লেলিস্টের লিংক পেস্ট করো:", fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = playlistLinkInput,
                            onValueChange = { playlistLinkInput = it },
                            placeholder = { Text("https://music.youtube.com/playlist?list=...", color = Color(0xFF7D8594), fontSize = 12.sp) },
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color(0xFF3A414E)
                            )
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val link = playlistLinkInput.trim()
                            showAddLinkDialog = false
                            playlistLinkInput = ""
                            if (link.isNotBlank()) addPlaylistByLink(link)
                        }
                    ) {
                        Text("Add", color = Color(0xFFFF6B84), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showAddLinkDialog = false
                        playlistLinkInput = ""
                    }) {
                        Text("Cancel", color = Color(0xFFB0B7C3))
                    }
                }
            )
        }

        if (showCreatePlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylistDialog = false },
                containerColor = Color(0xFF1C2029),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E0),
                title = { Text("New Playlist", fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        placeholder = { Text("Playlist name", color = Color(0xFF7D8594)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color(0xFF3A414E)
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (newPlaylistName.isNotBlank()) {
                                customPlaylists = customPlaylists + AccountPlaylistItem(
                                    id = "pl_${System.currentTimeMillis()}",
                                    browseId = "",
                                    title = newPlaylistName.trim(),
                                    subtitle = "Playlist • You",
                                    trackCount = savedTracks.size,
                                    coverUrl = savedTracks.firstOrNull()?.thumbnailUrl.orEmpty()
                                )
                                newPlaylistName = ""
                            }
                            showCreatePlaylistDialog = false
                        }
                    ) {
                        Text("Create", color = Color(0xFFFF6B84), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancel", color = Color(0xFFB0B7C3))
                    }
                }
            )
        }

        // Full-Screen Player with Swipe Down to Dismiss
        if (isPlayerExpanded && currentTrack != null) {
            val track = currentTrack!!
            val duration = MusicPlayerManager.durationMs.coerceAtLeast(1L)
            val liveProgress = (MusicPlayerManager.currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            val sliderValue = if (isDraggingSlider) dragSliderPosition else liveProgress
            val displayPositionMs = if (isDraggingSlider) (dragSliderPosition * duration).toLong() else MusicPlayerManager.currentPositionMs

            var dragOffsetY by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF2B1114), Color(0xFF1B0B0D), Color(0xFF110709))
                        )
                    )
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, dragAmount ->
                                if (dragAmount > 0f || dragOffsetY > 0f) {
                                    dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                }
                            },
                            onDragEnd = {
                                if (dragOffsetY > 180f) isPlayerExpanded = false
                                dragOffsetY = 0f
                            },
                            onDragCancel = { dragOffsetY = 0f }
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { isPlayerExpanded = false }) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimize",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF241012))
                                .border(1.dp, Color(0xFF3E2023), CircleShape)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSongMode) Color(0xFF472529) else Color.Transparent)
                                    .clickable { isSongMode = true }
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Headphones, contentDescription = "Song", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (!isSongMode) Color(0xFF472529) else Color.Transparent)
                                    .clickable { isSongMode = false }
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.SmartDisplay, contentDescription = "Video", tint = Color(0xFFD0B8BB), modifier = Modifier.size(18.dp))
                            }
                        }

                        IconButton(onClick = { showQueueSheet = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Queue", tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Box(contentAlignment = Alignment.Center) {
                        SharpTrackArtwork(
                            url = track.thumbnailUrl,
                            videoId = track.id,
                            contentDescription = track.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF241416))
                        )
                        if (showAudioLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 3.5.dp, modifier = Modifier.size(44.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFD0B8BB), modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (showAudioLoading) "Loading stream..." else track.artist,
                            color = Color(0xFFCBB2B5),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF2C1719))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.clickable {
                                    isLiked = !isLiked
                                    if (isLiked) isDisliked = false
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = "Like",
                                    tint = if (isLiked) Color(0xFFFF6B84) else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isLiked) "Liked" else "Like", color = Color.White, fontSize = 13.sp)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(modifier = Modifier.width(1.dp).height(16.dp).background(Color(0xFF4D3134)))
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = "Dislike",
                                tint = if (isDisliked) Color(0xFFFF6B84) else Color.White,
                                modifier = Modifier.size(18.dp).clickable {
                                    isDisliked = !isDisliked
                                    if (isDisliked) isLiked = false
                                }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF2C1719))
                                .clickable { showQueueSheet = true }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Up Next", tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Up Next", color = Color.White, fontSize = 13.sp)
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF2C1719))
                                .clickable { toggleSaveCurrentTrack() }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCurrentSaved) Icons.Default.PlaylistAddCheck else Icons.Default.PlaylistAdd,
                                contentDescription = "Save",
                                tint = if (isCurrentSaved) Color(0xFFFF6B84) else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isCurrentSaved) "Saved" else "Save", color = Color.White, fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Slider(
                        value = sliderValue,
                        onValueChange = { newValue ->
                            isDraggingSlider = true
                            dragSliderPosition = newValue
                        },
                        onValueChangeFinished = {
                            val targetMs = (dragSliderPosition * duration).toLong()
                            MusicPlayerManager.seekTo(targetMs)
                            isDraggingSlider = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color(0xFF472C2F)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(displayPositionMs), color = Color(0xFFCBB2B5), fontSize = 12.sp)
                        Text(formatDuration(MusicPlayerManager.durationMs), color = Color(0xFFCBB2B5), fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { MusicPlayerManager.toggleShuffle() }) {
                            Icon(
                                Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (MusicPlayerManager.shuffleEnabled) Color(0xFFFF6B84) else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        IconButton(onClick = { playPreviousTrack() }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(36.dp))
                        }

                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable {
                                    if (showAudioLoading) return@clickable
                                    if (MusicPlayerManager.durationMs == 0L && !MusicPlayerManager.isPlaying) {
                                        playTrack(track)
                                    } else {
                                        MusicPlayerManager.togglePlayPause()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (showAudioLoading) {
                                CircularProgressIndicator(color = Color(0xFF1B0B0D), strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                            } else {
                                Icon(
                                    imageVector = if (MusicPlayerManager.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color(0xFF1B0B0D),
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }

                        IconButton(onClick = { playNextTrack() }) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(36.dp))
                        }

                        IconButton(onClick = { MusicPlayerManager.cycleRepeatMode() }) {
                            val repeatIcon = if (MusicPlayerManager.repeatModeState == 2) Icons.Default.RepeatOne else Icons.Default.Repeat
                            Icon(
                                repeatIcon,
                                contentDescription = "Repeat",
                                tint = if (MusicPlayerManager.repeatModeState > 0) Color(0xFFFF6B84) else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showQueueSheet = true }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Color(0xFF5D3D40)))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "TUNEFLOW MIX • ${tracks.size} SONGS",
                            color = Color(0xFFE3CED0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }

                if (showQueueSheet) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.65f))
                            .clickable { showQueueSheet = false }
                    ) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(0.62f)
                                .clickable(enabled = false) {},
                            color = Color(0xFF1E0E10),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Up Next (${tracks.size})", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    IconButton(onClick = { showQueueSheet = false }) {
                                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))

                                val queueListState = rememberLazyListState()
                                val activeQueueIndex = tracks.indexOfFirst { it.id == currentTrack?.id }
                                LaunchedEffect(showQueueSheet, currentTrack?.id, tracks.size) {
                                    if (activeQueueIndex >= 0) {
                                        queueListState.scrollToItem((activeQueueIndex - 1).coerceAtLeast(0))
                                    }
                                }

                                LazyColumn(
                                    state = queueListState,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(tracks) { _, item ->
                                        val active = item.id == currentTrack?.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (active) Color(0xFF38191D) else Color(0xFF261215))
                                                .clickable {
                                                    playTrack(item)
                                                    showQueueSheet = false
                                                }
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SharpTrackArtwork(
                                                url = item.thumbnailUrl,
                                                videoId = item.id,
                                                contentDescription = item.title,
                                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    color = if (active) Color(0xFFFF6B84) else Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = item.artist,
                                                    color = Color(0xFFCBB2B5),
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GmailSignInWebDialog(
    onDismiss: () -> Unit,
    onAccountDetected: (String, String, String) -> Unit
) {
    var pageTitle by remember { mutableStateOf("Sign in to YouTube Music") }
    var currentUrl by remember { mutableStateOf("https://music.youtube.com") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF12151C)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A1F29))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pageTitle, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(currentUrl, color = Color(0xFF9AA2B1), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = {
                            val ytCookie = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                            val googleCookie = CookieManager.getInstance().getCookie("https://accounts.google.com").orEmpty()
                            val bestCookie = if (ytCookie.isNotBlank()) ytCookie else googleCookie
                            onAccountDetected("Google Account", bestCookie, "")
                        }
                    ) {
                        Text("Done", color = Color(0xFFFF6B84), fontWeight = FontWeight.Bold)
                    }
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            webChromeClient = object : WebChromeClient() {
                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) pageTitle = title
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        val ytCookie = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                                        if (ytCookie.contains("SAPISID=")) {
                                            onAccountDetected("Google Account", ytCookie, "")
                                        }
                                    }
                                }
                            }

                            loadUrl("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com%2F")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PopupMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        color = Color(0xFFF2E2E2),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFF3A2F2F), modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(label, color = Color(0xFF262222), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SharpTrackArtwork(
    url: String,
    videoId: String?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallbackChain = remember(url, videoId) {
        buildList {
            if (url.isNotBlank() && url.contains("lh3.googleusercontent.com")) add(url)
            if (!videoId.isNullOrBlank()) {
                add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
            }
            if (url.isNotBlank()) add(url)
        }.distinct()
    }

    var chainIndex by remember(fallbackChain) { mutableIntStateOf(0) }
    val activeUrl = fallbackChain.getOrNull(chainIndex).orEmpty()

    val request = remember(activeUrl) {
        ImageRequest.Builder(context)
            .data(activeUrl)
            .size(Size.ORIGINAL)
            .crossfade(false)
            .build()
    }

    if (activeUrl.isNotBlank()) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onError = {
                if (chainIndex < fallbackChain.lastIndex) chainIndex += 1
            },
            modifier = modifier.background(Color(0xFF202530))
        )
    } else {
        Box(modifier = modifier.background(Color(0xFF202530)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF6B7382), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    lightTheme: Boolean,
    onClick: () -> Unit
) {
    val activeColor = if (lightTheme) Color(0xFF8B1E1E) else Color.White
    val inactiveColor = if (lightTheme) Color(0xFF8D6E6E) else Color(0xFF9EA5B2)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected && lightTheme) Color(0xFFF8D7DA) else Color.Transparent
                )
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeColor else inactiveColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) activeColor else inactiveColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

private suspend fun MusicRepository.searchTracksOrDefault(mood: String, query: String): List<TrackItem> {
    return getTracks(mood, query)
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun loadCustomPlaylists(prefs: android.content.SharedPreferences): List<AccountPlaylistItem> {
    val defaultLiked = AccountPlaylistItem(
        id = "pl_liked",
        browseId = "FEmusic_liked_videos",
        title = "Liked Music",
        subtitle = "Auto playlist",
        trackCount = 0,
        coverUrl = ""
    )
    val raw = prefs.getString("custom_playlists_json", null)
    if (raw.isNullOrBlank()) return listOf(defaultLiked)
    return runCatching {
        val arr = JSONArray(raw)
        val list = mutableListOf<AccountPlaylistItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val browseId = o.optString("browseId")
            val title = o.optString("title")
            if (id.isBlank() || title.isBlank()) continue
            list.add(
                AccountPlaylistItem(
                    id = id,
                    browseId = browseId,
                    title = title,
                    subtitle = o.optString("subtitle"),
                    trackCount = o.optInt("trackCount", 0),
                    coverUrl = o.optString("coverUrl")
                )
            )
        }
        if (list.none { it.id == "pl_liked" }) list.add(0, defaultLiked)
        list
    }.getOrElse { listOf(defaultLiked) }
}

private fun saveCustomPlaylists(prefs: android.content.SharedPreferences, playlists: List<AccountPlaylistItem>) {
    runCatching {
        val arr = JSONArray()
        playlists.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("browseId", p.browseId)
                put("title", p.title)
                put("subtitle", p.subtitle)
                put("trackCount", p.trackCount)
                put("coverUrl", p.coverUrl)
            })
        }
        prefs.edit().putString("custom_playlists_json", arr.toString()).apply()
    }
}
