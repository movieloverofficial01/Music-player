package com.example.tuneflow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.tuneflow.data.MusicRepository
import com.example.tuneflow.model.TrackItem
import com.example.tuneflow.player.MusicPlayerManager
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(repository: MusicRepository = remember { MusicRepository() }) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val moods = listOf("All", "Energize", "Feel good", "Workout", "Relax")
    var selectedMood by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var currentTrack by remember { mutableStateOf<TrackItem?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedMood, searchQuery) {
        tracks = repository.getTracks(selectedMood, searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0E))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = "TuneFlow Music",
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search songs or artists...", color = Color.Gray) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.LightGray) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFFFF2E55),
                unfocusedBorderColor = Color(0xFF2A2A32)
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            moods.forEach { mood ->
                val active = mood == selectedMood
                FilterChip(
                    selected = active,
                    onClick = { selectedMood = mood },
                    label = { Text(mood, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.White,
                        selectedLabelColor = Color.Black,
                        containerColor = Color(0xFF18181E),
                        labelColor = Color.LightGray
                    )
                )
            }
        }

        statusMessage?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = msg, color = Color(0xFFFF8A9B), style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(tracks, key = { it.id }) { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (currentTrack?.id == track.id) Color(0xFF1D1A24) else Color(0xFF131318))
                        .clickable {
                            currentTrack = track
                            scope.launch {
                                val streamUrl = repository.getStreamUri(track.id)
                                if (!streamUrl.isNullOrBlank()) {
                                    statusMessage = null
                                    MusicPlayerManager.playUrl(context, streamUrl)
                                    isPlaying = true
                                } else {
                                    statusMessage = "StreamResolver এ স্ট্রিম ইউআরএল যুক্ত করলে এই গান প্লে হবে।"
                                }
                            }
                        }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            color = Color.Gray,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        currentTrack?.let { activeTrack ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E1E26))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = activeTrack.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeTrack.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(activeTrack.artist, color = Color.LightGray, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                IconButton(onClick = {
                    MusicPlayerManager.togglePlayPause(context)
                    isPlaying = !isPlaying
                }) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play or Pause",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
