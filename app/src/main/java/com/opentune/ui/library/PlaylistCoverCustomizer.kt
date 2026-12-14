package com.opentune.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opentune.data.library.LibraryStore
import com.opentune.data.library.LocalPlaylist
import com.opentune.data.model.ROW_ART_PX
import com.opentune.data.model.artworkAt
import com.opentune.ui.components.Artwork
import com.opentune.ui.components.FloatingCard
import com.opentune.ui.components.PlaylistCover
import com.opentune.ui.components.rememberHaptics
import com.opentune.ui.theme.Icon
import com.opentune.ui.theme.Text

data class CoverGradientPreset(
    val token: String,
    val label: String,
    val start: Color,
    val end: Color,
)

object PlaylistCoverPresets {
    val all: List<CoverGradientPreset> = listOf(
        CoverGradientPreset("gradient:sunset", "Sunset", Color(0xFFFF6B4A), Color(0xFF8E24AA)),
        CoverGradientPreset("gradient:ocean", "Ocean", Color(0xFF00B4D8), Color(0xFF1D3557)),
        CoverGradientPreset("gradient:emerald", "Emerald", Color(0xFF2EC4B6), Color(0xFF0B4F3C)),
        CoverGradientPreset("gradient:midnight", "Midnight", Color(0xFF4F46E5), Color(0xFF0F172A)),
        CoverGradientPreset("gradient:rose", "Rose", Color(0xFFEC4899), Color(0xFF701A75)),
        CoverGradientPreset("gradient:citron", "Citron", Color(0xFFC5F74F), Color(0xFF1E3A2F)),
    )

    fun find(token: String?): CoverGradientPreset? =
        if (token != null && token.startsWith("gradient:")) all.firstOrNull { it.token == token } else null
}

@Composable
fun PlaylistCoverSurface(
    coverUrl: String?,
    name: String,
    songCovers: List<String?>,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    artPx: Int = ROW_ART_PX,
    named: Boolean = false,
) {
    val preset = PlaylistCoverPresets.find(coverUrl)
    when {
        preset != null -> {
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(preset.start, preset.end))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        !coverUrl.isNullOrBlank() -> {
            Artwork(coverUrl.artworkAt(artPx), modifier, shape = shape)
        }
        else -> {
            PlaylistCover(name, songCovers, modifier, shape, named = named)
        }
    }
}

@Composable
fun PlaylistCoverPickerSheet(
    playlist: LocalPlaylist,
    onDismiss: () -> Unit,
) {
    val haptics = rememberHaptics()
    val current = playlist.coverUrl
    val trackArts = playlist.songs.mapNotNull { it.thumbnailUrl }.distinct().take(16)

    FloatingCard(onDismiss = onDismiss, title = "Customize cover") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable {
                        haptics.tick()
                        LibraryStore.setPlaylistCover(playlist.id, null)
                        onDismiss()
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.GridView, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text("Default 2×2 collage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Automatically built from songs in this playlist", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (current == null) Icon(Icons.Rounded.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gradient covers", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(PlaylistCoverPresets.all, key = { it.token }) { preset ->
                        val selected = current == preset.token
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                haptics.tick()
                                LibraryStore.setPlaylistCover(playlist.id, preset.token)
                                onDismiss()
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(preset.start, preset.end)))
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                                        else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (selected) Icons.Rounded.Check else Icons.Rounded.AutoAwesome,
                                    contentDescription = preset.label,
                                    tint = Color.White,
                                )
                            }
                            Text(preset.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (trackArts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Use a song's artwork", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(trackArts, key = { it }) { artUrl ->
                            val selected = current == artUrl
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                                        else Modifier,
                                    )
                                    .clickable {
                                        haptics.tick()
                                        LibraryStore.setPlaylistCover(playlist.id, artUrl)
                                        onDismiss()
                                    },
                            ) {
                                Artwork(artUrl.artworkAt(ROW_ART_PX), Modifier.fillMaxSize(), shape = RoundedCornerShape(16.dp))
                                if (selected) {
                                    Box(
                                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Check, "Selected", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
