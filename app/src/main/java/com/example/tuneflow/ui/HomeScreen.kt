package com.example.tuneflow.ui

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
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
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
import coil.compose.AsyncImage
import com.example.tuneflow.data.MusicRepository
import com.example.tuneflow.data.StreamResolver
import com.example.tuneflow.model.TrackItem
import com.example.tuneflow.player.MusicPlayerManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { MusicRepository() }
    val streamResolver = remember { StreamResolver() }

    val moods = listOf("All", "Energize", "Feel good", "Workout", "Relax")
    var selectedMood by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var currentTrack by remember { mutableStateOf<TrackItem?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Full-screen player & queue state
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var isSongMode by remember { mutableStateOf(true) }
    var isLiked by remember { mutableStateOf(false) }
    var isDisliked by remember { mutableStateOf(false) }
    var isSaved by remember { mutableStateOf(false) }

    // Slider drag state
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragSliderPosition by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        MusicPlayerManager.initialize(context)
        isLoading = true
        tracks = repository.getMoodTracks("All")
        currentTrack = tracks.firstOrNull()
        isLoading = false
    }

    // Periodic progress sync while playing
    LaunchedEffect(MusicPlayerManager.isPlaying, currentTrack) {
        while (true) {
            MusicPlayerManager.syncProgress()
            delay(400L)
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            tracks = repository.getMoodTracks(selectedMood)
            return@LaunchedEffect
        }
        delay(450L)
        isLoading = true
        tracks = repository.search(searchQuery, if (selectedMood == "All") "Energize" else selectedMood)
        isLoading = false
    }

    fun playTrack(track: TrackItem) {
        currentTrack = track
        isLiked = false
        isDisliked = false
        statusMessage = null
        scope.launch {
            val streamUrl = streamResolver.resolveAudioStreamUrl(track.id)
            if (!streamUrl.isNullOrBlank()) {
                MusicPlayerManager.playUrl(context, streamUrl)
            } else {
                statusMessage = "এই গানটির স্ট্রিম লিংক পাওয়া যায়নি, পরের গান চেষ্টা করুন।"
            }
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

    if (isPlayerExpanded) {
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
            .background(Color(0xFF0B0B0F))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "TuneFlow Music",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search songs, artists...", color = Color(0xFF8E8E98)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF8E8E98)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF8E8E98))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF16161D),
                    unfocusedContainerColor = Color(0xFF16161D),
                    focusedBorderColor = Color(0xFFFF3B5C),
                    unfocusedBorderColor = Color(0xFF262630)
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(moods) { mood ->
                    val active = mood == selectedMood
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                selectedMood = mood
                                searchQuery = ""
                                scope.launch {
                                    isLoading = true
                                    tracks = repository.getMoodTracks(mood)
                                    isLoading = false
                                }
                            },
                        color = if (active) Color.White else Color(0xFF1B1B23),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = mood,
                            color = if (active) Color.Black else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = msg, color = Color(0xFFFF8A9B), fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isLoading) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFFFF3B5C))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(tracks) { track ->
                        val isCurrent = track.id == currentTrack?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCurrent) Color(0xFF231920) else Color(0xFF15151C))
                                .clickable { playTrack(track) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = track.thumbnailUrl,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    color = if (isCurrent) Color(0xFFFF6B84) else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = track.artist,
                                    color = Color(0xFF9A9AA6),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCurrent) {
                                Icon(
                                    imageVector = if (MusicPlayerManager.isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(0xFFFF3B5C)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Mini-Player (Tap anywhere to expand full screen)
        currentTrack?.let { track ->
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { isPlayerExpanded = true },
                color = Color(0xFF1E1E28),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 6.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                color = Color(0xFFA5A5B2),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { playPreviousTrack() }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                        }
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
                        IconButton(onClick = { playNextTrack() }) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                        }
                    }

                    val progress = if (MusicPlayerManager.durationMs > 0L) {
                        (MusicPlayerManager.currentPositionMs.toFloat() / MusicPlayerManager.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = Color.White,
                        trackColor = Color(0xFF333340)
                    )
                }
            }
        }

        // Full-Screen YouTube Music Style Player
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

                        // Top Bar: Down arrow, Song/Video toggle pill, More options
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
                                        .clickable {
                                            isSongMode = false
                                            statusMessage = "অডিও মোডে স্ট্রিম হচ্ছে"
                                        }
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

                        // Large Rounded Album Art
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF241416))
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        // Song Title & Artist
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
                                text = track.artist,
                                color = Color(0xFFCBB2B5),
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Action Pills Row: Like/Dislike | Lyrics | Save
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Like / Dislike Combined Pill
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF2C1719))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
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
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(16.dp)
                                        .background(Color(0xFF4D3134))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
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

                            // Queue / Lyrics Pill
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF2C1719))
                                    .clickable { showQueueSheet = true }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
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
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // Save Pill
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF2C1719))
                                    .clickable { isSaved = !isSaved }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.PlaylistAddCheck else Icons.Default.PlaylistAdd,
                                    contentDescription = "Save",
                                    tint = if (isSaved) Color(0xFFFF6B84) else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSaved) "Saved" else "Save",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Draggable Seek Bar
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

                        // Transport Controls: Shuffle | Previous | Big White Play/Pause | Next | Repeat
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
                                        if (MusicPlayerManager.durationMs == 0L && !MusicPlayerManager.isPlaying) {
                                            playTrack(track)
                                        } else {
                                            MusicPlayerManager.togglePlayPause()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (MusicPlayerManager.isBuffering) {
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

                        // Bottom Queue Handle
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

                    // Up Next / Queue Overlay Sheet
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
                                                AsyncImage(
                                                    model = item.thumbnailUrl,
                                                    contentDescription = item.title,
                                                    contentScale = ContentScale.Crop,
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

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
