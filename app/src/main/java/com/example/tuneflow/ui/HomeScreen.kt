package com.example.tuneflow.ui

import android.annotation.SuppressLint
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.tuneflow.data.MusicRepository
import com.example.tuneflow.model.TrackItem
import com.example.tuneflow.player.MusicPlayerManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private data class FeaturedPlaylist(
    val title: String,
    val subtitle: String,
    val query: String,
    val coverUrl: String,
    val accentColor: Color
)

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { MusicRepository() }
    val prefs = remember { context.getSharedPreferences("tuneflow_auth", android.content.Context.MODE_PRIVATE) }

    val moods = listOf("Relax", "Sleep", "Romance", "Sad", "Energize")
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
    var currentTrack by remember { mutableStateOf<TrackItem?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isResolvingAudio by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    // Profile Popup & Gmail Login State
    var showProfilePopup by remember { mutableStateOf(false) }
    var showGmailSignInDialog by remember { mutableStateOf(false) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var manualTokenInput by remember { mutableStateOf("") }
    var signedInAccountLabel by remember {
        mutableStateOf(prefs.getString("account_label", null))
    }

    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var isSongMode by remember { mutableStateOf(true) }
    var isLiked by remember { mutableStateOf(false) }
    var isDisliked by remember { mutableStateOf(false) }

    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragSliderPosition by remember { mutableFloatStateOf(0f) }

    val isCurrentSaved = currentTrack != null && savedTracks.any { it.id == currentTrack?.id }
    val showAudioLoading = isResolvingAudio || MusicPlayerManager.isBuffering
    val badgeText = remember(signedInAccountLabel) {
        val clean = signedInAccountLabel?.trim().orEmpty()
        if (clean.isEmpty()) "TF" else clean.take(2).uppercase(Locale.US)
    }

    LaunchedEffect(Unit) {
        MusicPlayerManager.initialize(context)
        isLoading = true
        tracks = repository.getTracks("Romance", "")
        currentTrack = tracks.firstOrNull()
        isLoading = false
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

    fun saveAccount(label: String?) {
        signedInAccountLabel = label
        prefs.edit().putString("account_label", label).apply()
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
                MusicPlayerManager.playUrl(context, streamUrl)
            } else {
                statusMessage = "এই গানটির স্ট্রিম লিংক পাওয়া যায়নি, পরের গান চেষ্টা করুন।"
            }
            isResolvingAudio = false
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
    }

    if (showProfilePopup) {
        BackHandler { showProfilePopup = false }
    } else if (isPlayerExpanded) {
        BackHandler {
            if (showQueueSheet) {
                showQueueSheet = false
            } else {
                isPlayerExpanded = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A232B),
                        Color(0xFF0E1116),
                        Color(0xFF090A0D)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF0033)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Music",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Notifications",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (signedInAccountLabel != null) Color(0xFFFF0033) else Color(0xFF262A34))
                            .clickable { showProfilePopup = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = badgeText,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Compact Search Box
            if (selectedTab == 1) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(50.dp),
                    placeholder = {
                        Text(
                            text = "Search songs...",
                            color = Color(0xFF9AA0AC),
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF9AA0AC),
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(32.dp)
                            ) {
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
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                    shape = RoundedCornerShape(12.dp),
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

            // Mood Chips Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(moods) { mood ->
                    val active = mood == selectedMood
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selectedMood = mood
                                searchQuery = ""
                                scope.launch {
                                    isLoading = true
                                    tracks = repository.getTracks(mood, "")
                                    isLoading = false
                                }
                            },
                        color = if (active) Color.White else Color(0xFF232832).copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = mood,
                            color = if (active) Color.Black else Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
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

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Loading songs...", color = Color(0xFFB0B7C3), fontSize = 13.sp)
                    }
                }
            } else {
                val listToShow = if (selectedTab == 2) savedTracks else tracks

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 145.dp)
                ) {
                    if (selectedTab == 0) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Song mixes",
                                    color = Color.White,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .border(1.dp, Color(0xFF3A414E), CircleShape)
                                        .clickable {
                                            tracks.firstOrNull()?.let { playTrack(it) }
                                        },
                                    color = Color(0xFF14181F).copy(alpha = 0.7f),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "Play all",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    } else if (selectedTab == 2) {
                        item {
                            Text(
                                text = "Saved songs (${savedTracks.size})",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    } else if (selectedTab == 3) {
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
                                        text = "TuneFlow High-Bitrate Stream",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "80MB Cache + Background MediaSession active",
                                        color = Color(0xFFA6AEBC),
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }

                    val displayRows = if (selectedTab == 0) listToShow.take(4) else listToShow
                    items(displayRows) { track ->
                        val isCurrent = track.id == currentTrack?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { playTrack(track) }
                                .background(if (isCurrent) Color.White.copy(alpha = 0.06f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 7.dp),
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
                                        contentDescription = "Options",
                                        tint = Color(0xFFD0D6E0)
                                    )
                                }
                            }
                        }
                    }

                    if (selectedTab == 0) {
                        item {
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Featured playlists for you",
                                    color = Color.White,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(featuredPlaylists) { playlist ->
                                    Column(
                                        modifier = Modifier
                                            .width(172.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(playlist.accentColor)
                                            .clickable {
                                                scope.launch {
                                                    isLoading = true
                                                    tracks = repository.searchTracksOrDefault(selectedMood, playlist.query)
                                                    isLoading = false
                                                }
                                            }
                                            .padding(10.dp)
                                    ) {
                                        SharpTrackArtwork(
                                            url = playlist.coverUrl,
                                            videoId = null,
                                            contentDescription = playlist.title,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(148.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = playlist.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = playlist.subtitle,
                                            color = Color(0xFFD6DCE5),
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

        // Mini-Player + Bottom Navigation Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xFF13151A))
                .navigationBarsPadding()
        ) {
            currentTrack?.let { track ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1B1E26))
                        .clickable { isPlayerExpanded = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SharpTrackArtwork(
                            url = track.thumbnailUrl,
                            videoId = track.id,
                            contentDescription = track.title,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (showAudioLoading) "Loading audio..." else track.artist,
                                color = if (showAudioLoading) Color(0xFFFF8A9B) else Color(0xFFA8B0BD),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (showAudioLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(22.dp)
                            )
                        } else {
                            IconButton(onClick = {
                                if (MusicPlayerManager.durationMs == 0L && !MusicPlayerManager.isPlaying) {
                                    playTrack(track)
                                } else {
                                    MusicPlayerManager.togglePlayPause()
                                }
                            }) {
                                Icon(
                                    imageVector = if (MusicPlayerManager.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    if (showAudioLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                            color = Color(0xFFFF3B5C),
                            trackColor = Color(0xFF323745)
                        )
                    } else {
                        val progress = if (MusicPlayerManager.durationMs > 0L) {
                            (MusicPlayerManager.currentPositionMs.toFloat() / MusicPlayerManager.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = Color.White,
                            trackColor = Color(0xFF323745)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    label = "Home",
                    selected = selectedTab == 0,
                    icon = if (selectedTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                    onClick = { selectedTab = 0 }
                )
                BottomNavItem(
                    label = "Search",
                    selected = selectedTab == 1,
                    icon = Icons.Default.Search,
                    onClick = { selectedTab = 1 }
                )
                BottomNavItem(
                    label = "Library",
                    selected = selectedTab == 2,
                    icon = if (selectedTab == 2) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    onClick = { selectedTab = 2 }
                )
                BottomNavItem(
                    label = "Upgrade",
                    selected = selectedTab == 3,
                    icon = if (selectedTab == 3) Icons.Filled.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                    onClick = { selectedTab = 3 }
                )
            }
        }

        // TF Profile & Gmail Sign-in Pop-up Sheet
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
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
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
                        // Primary Sign in with Gmail card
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
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (signedInAccountLabel != null) "Signed in" else "Sign in with Gmail",
                                        color = Color(0xFF1D1B1B),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (signedInAccountLabel != null) {
                                        Text(
                                            text = signedInAccountLabel.orEmpty(),
                                            color = Color(0xFF5C4B4B),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Log in with token / Sign out option
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    if (signedInAccountLabel != null) {
                                        saveAccount(null)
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
                                    imageVector = if (signedInAccountLabel != null) Icons.Default.Logout else Icons.Default.Key,
                                    contentDescription = null,
                                    tint = Color(0xFF3A2F2F),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = if (signedInAccountLabel != null) "Sign out" else "Log in with token",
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
                                statusMessage = "Saved songs: ${savedTracks.size} • Mood: $selectedMood"
                            }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        PopupMenuRow(
                            icon = Icons.Default.Hub,
                            label = "Integrations",
                            onClick = {
                                showProfilePopup = false
                                statusMessage = "ExoPlayer + InnerTube stream engine active"
                            }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        PopupMenuRow(
                            icon = Icons.Default.Settings,
                            label = "Settings",
                            onClick = {
                                showProfilePopup = false
                                selectedTab = 3
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "TuneFlow Music",
                            color = Color(0xFFB3261E),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Gmail Account & Stream Sync",
                            color = Color(0xFF6A5E5E),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Gmail / Google Sign-in WebView Dialog
        if (showGmailSignInDialog) {
            GmailSignInWebDialog(
                onDismiss = { showGmailSignInDialog = false },
                onAccountDetected = { accountInfo ->
                    saveAccount(accountInfo)
                    showGmailSignInDialog = false
                    statusMessage = "Gmail connected: $accountInfo"
                }
            )
        }

        // Manual Gmail / Cookie Token Dialog
        if (showTokenDialog) {
            AlertDialog(
                onDismissRequest = { showTokenDialog = false },
                containerColor = Color(0xFF1C2029),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E0),
                title = { Text("Gmail / Session Token", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "আপনার Gmail ঠিকানা বা সেশন টোকেন লিখুন:",
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = manualTokenInput,
                            onValueChange = { manualTokenInput = it },
                            placeholder = { Text("example@gmail.com", color = Color(0xFF7D8594)) },
                            singleLine = true,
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
                                saveAccount(manualTokenInput.trim())
                                manualTokenInput = ""
                            }
                            showTokenDialog = false
                        }
                    ) {
                        Text("Save", color = Color(0xFFFF6B84), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTokenDialog = false }) {
                        Text("Cancel", color = Color(0xFFB0B7C3))
                    }
                }
            )
        }

        // Full-Screen Player
        AnimatedVisibility(
            visible = isPlayerExpanded && currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            currentTrack?.let { track ->
                val duration = MusicPlayerManager.durationMs.coerceAtLeast(1L)
                val liveProgress = (MusicPlayerManager.currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                val sliderValue = if (isDraggingSlider) dragSliderPosition else liveProgress
                val displayPositionMs = if (isDraggingSlider) (dragSliderPosition * duration).toLong() else MusicPlayerManager.currentPositionMs

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF2B1114),
                                    Color(0xFF1B0B0D),
                                    Color(0xFF110709)
                                )
                            )
                        )
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))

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
                                    modifier = Modifier.size(30.dp)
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
                                    Icon(
                                        imageVector = Icons.Default.Headphones,
                                        contentDescription = "Song",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (!isSongMode) Color(0xFF472529) else Color.Transparent)
                                        .clickable { isSongMode = false }
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SmartDisplay,
                                        contentDescription = "Video",
                                        tint = Color(0xFFD0B8BB),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            IconButton(onClick = { showQueueSheet = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Queue",
                                    tint = Color.White
                                )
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
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 3.5.dp,
                                        modifier = Modifier.size(44.dp)
                                    )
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
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = Color(0xFFD0B8BB),
                                    modifier = Modifier.size(22.dp)
                                )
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
                                    Text(
                                        text = if (isLiked) "Liked" else "Like",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(16.dp)
                                        .background(Color(0xFF4D3134))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Icon(
                                    imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                    contentDescription = "Dislike",
                                    tint = if (isDisliked) Color(0xFFFF6B84) else Color.White,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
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
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Up Next",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Up Next",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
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
                                Text(
                                    text = if (isCurrentSaved) "Saved" else "Save",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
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
                            Text(
                                text = formatDuration(displayPositionMs),
                                color = Color(0xFFCBB2B5),
                                fontSize = 12.sp
                            )
                            Text(
                                text = formatDuration(MusicPlayerManager.durationMs),
                                color = Color(0xFFCBB2B5),
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { MusicPlayerManager.toggleShuffle() }) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (MusicPlayerManager.shuffleEnabled) Color(0xFFFF6B84) else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            IconButton(onClick = { playPreviousTrack() }) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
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
                                    CircularProgressIndicator(
                                        color = Color(0xFF1B0B0D),
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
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
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Next",
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
                            }

                            IconButton(onClick = { MusicPlayerManager.cycleRepeatMode() }) {
                                val repeatIcon = if (MusicPlayerManager.repeatModeState == 2) {
                                    Icons.Default.RepeatOne
                                } else {
                                    Icons.Default.Repeat
                                }
                                Icon(
                                    imageVector = repeatIcon,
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
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF5D3D40))
                            )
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
                                        Text(
                                            text = "Up Next (${tracks.size})",
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(onClick = { showQueueSheet = false }) {
                                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(8.dp))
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
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GmailSignInWebDialog(
    onDismiss: () -> Unit,
    onAccountDetected: (String) -> Unit
) {
    var pageTitle by remember { mutableStateOf("Sign in with Google") }
    var currentUrl by remember { mutableStateOf("https://accounts.google.com/ServiceLogin?service=mail") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = Color(0xFF12151C)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A1F29))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pageTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentUrl,
                            color = Color(0xFF9AA2B1),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            val cookies = CookieManager.getInstance().getCookie("https://accounts.google.com")
                            val label = if (!cookies.isNullOrBlank()) "Gmail User" else "Google Account"
                            onAccountDetected(label)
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
                            settings.userAgentString =
                                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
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
                                        if (url.contains("mail.google.com") || url.contains("myaccount.google.com")) {
                                            view?.evaluateJavascript(
                                                "(function(){ var m = document.body.innerText.match(/[a-zA-Z0-9._%+-]+@gmail\\.com/); return m ? m[0] : ''; })();"
                                            ) { emailResult ->
                                                val cleaned = emailResult?.trim('"').orEmpty()
                                                if (cleaned.contains("@gmail.com")) {
                                                    onAccountDetected(cleaned)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            loadUrl("https://accounts.google.com/ServiceLogin?service=mail")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PopupMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF3A2F2F),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = label,
                color = Color(0xFF262222),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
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
            if (url.isNotBlank() && url.contains("lh3.googleusercontent.com")) {
                add(url)
            }
            if (!videoId.isNullOrBlank()) {
                add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
            }
            if (url.isNotBlank()) {
                add(url)
            }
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
                if (chainIndex < fallbackChain.lastIndex) {
                    chainIndex += 1
                }
            },
            modifier = modifier.background(Color(0xFF202530))
        )
    } else {
        Box(
            modifier = modifier.background(Color(0xFF202530)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = Color(0xFF6B7382),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color(0xFF9EA5B2),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFF9EA5B2),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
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
