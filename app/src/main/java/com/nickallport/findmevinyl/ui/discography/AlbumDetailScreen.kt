package com.nickallport.findmevinyl.ui.discography

import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import com.nickallport.findmevinyl.discography.ReleaseFormats
import com.nickallport.findmevinyl.discography.PressingSummary
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import com.nickallport.findmevinyl.ui.brand.RecordSpinner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import com.nickallport.findmevinyl.discography.Track
import com.nickallport.findmevinyl.artist.ArtistSuggestion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nickallport.findmevinyl.discography.AlbumDetails
import com.nickallport.findmevinyl.discography.CountryNames
import com.nickallport.findmevinyl.discography.Pressing
import com.nickallport.findmevinyl.discography.TrackSection
import com.nickallport.findmevinyl.discography.TrackSections
import com.nickallport.findmevinyl.ui.common.SquareImage

sealed class AlbumDetailState {
    object Loading : AlbumDetailState()
    /** [reason] says why in words for the user, when it is known. */
    data class Failed(val reason: String? = null) : AlbumDetailState()

    /** The album was added by hand, so MusicBrainz has no details for it and none are asked for. */
    object AddedByHand : AlbumDetailState()

    /**
     * [switchingTo] is the release being loaded after the user chose another pressing, and
     * [switchFailed] says the last such choice could not be loaded. The details stay as they were.
     */
    data class Loaded(
        val details: AlbumDetails,
        val switchingTo: String? = null,
        val switchFailed: Boolean = false
    ) : AlbumDetailState()
}

/**
 * The page for one album: cover, title, artist, owned and want buttons, then what MusicBrainz knows
 * about one pressing of it (the earliest vinyl one to start with), the album's rating and a list of
 * its other pressings. Tapping one of them shows that pressing instead. The title and artist come
 * from the caller so they show while the details load.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    title: String,
    artistName: String,
    album: AlbumUiModel?,
    state: AlbumDetailState,
    onRetry: () -> Unit,
    onToggleOwned: () -> Unit,
    onToggleWanted: () -> Unit,
    loadCover: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
    onSelectPressing: (String) -> Unit = {},
    /** Saves the formats and the note the user gives for their own copy of an album they own. */
    onSaveCopy: (copies: List<AlbumCopy>) -> Unit = {},
    /** Chooses a pressing as the user's own copy, or takes the choice away with null. */
    onMarkMyPressing: (Pressing?) -> Unit = {},
    /** Chooses the format a wanted album is wanted on, or null for any. */
    onSetWantFormat: (String?) -> Unit = {},
    /** Opens the artist's page. When null the artist's name is plain text. */
    onOpenArtist: (() -> Unit)? = null,
    /** Opens the page for changing an album added by hand. Without it there is no button. */
    onEditAlbum: (() -> Unit)? = null,
    /** Asks the user to choose a cover image, for an album added by hand. Without it there is no button. */
    onChooseCover: (() -> Unit)? = null,
    /** Takes the chosen cover image away. */
    onRemoveCover: (() -> Unit)? = null,
    /** Finds artists for the track artist chooser. Without it the tracklist cannot be edited. */
    suggestTrackArtists: (suspend (String) -> List<ArtistSuggestion>)? = null,
    /** Chooses the artist of a track (disc and place on it, and its title), or puts MusicBrainz's credit back with null. */
    onSetTrackArtist: (discIndex: Int, trackIndex: Int, title: String, artist: PickedArtist?) -> Unit = { _, _, _, _ -> }
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // The cover chosen for an album added by hand is part of the key, so the picture is loaded again when it changes.
        SquareImage(
            key = "$albumId#${album?.cover.orEmpty()}",
            load = { loadCover(albumId) },
            imageTag = "detail_cover_image",
            placeholderTag = "detail_cover_placeholder",
            modifier = if (onChooseCover != null) Modifier.clickable(onClick = onChooseCover) else Modifier,
            size = 220.dp
        )
        if (onChooseCover != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onChooseCover, modifier = Modifier.testTag("detail_change_cover")) {
                    Text(if (album?.cover != null) "Change cover image" else "Add cover image")
                }
                if (album?.cover != null && onRemoveCover != null) {
                    TextButton(onClick = onRemoveCover, modifier = Modifier.testTag("detail_remove_cover")) { Text("Remove cover image") }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag("detail_title")
        )
        Text(
            text = artistName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .then(if (onOpenArtist != null) Modifier.clickable(onClick = onOpenArtist) else Modifier)
                .testTag("detail_artist")
        )
        if (onEditAlbum != null) {
            TextButton(onClick = onEditAlbum, modifier = Modifier.testTag("detail_edit_album")) { Text("Edit this album") }
        }

        if (album != null) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (album.owned) {
                    Button(onClick = onToggleOwned, modifier = Modifier.testTag("detail_owned_toggle")) {
                        Text("Owned")
                    }
                } else {
                    OutlinedButton(onClick = onToggleOwned, modifier = Modifier.testTag("detail_owned_toggle")) {
                        Text("Mark as owned")
                    }
                }
                // An owned album can be wanted too, such as a worn copy to replace.
                OutlinedButton(onClick = onToggleWanted, modifier = Modifier.testTag("detail_want_toggle")) {
                    Text(if (album.wanted) "Wanted" else "+ Want")
                }
            }
            if (album.wanted) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Want it on",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = album.wantFormat == null,
                        onClick = { onSetWantFormat(null) },
                        label = { Text("Any") },
                        modifier = Modifier.testTag("want_format_any")
                    )
                    ReleaseFormats.displayOrder.forEach { label ->
                        FilterChip(
                            selected = album.wantFormat == label,
                            onClick = { onSetWantFormat(label) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("want_format_$label")
                        )
                    }
                }
            }
            if (album.owned) {
                Spacer(Modifier.height(16.dp))
                val details = (state as? AlbumDetailState.Loaded)?.details
                MyCopySection(
                    album = album,
                    onSave = onSaveCopy,
                    shownPressing = details?.pressings?.firstOrNull { it.releaseId == details.pressingId },
                    onMarkPressing = onMarkMyPressing
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        when (state) {
            AlbumDetailState.Loading -> RecordSpinner(modifier = Modifier.testTag("detail_loading"))
            AlbumDetailState.AddedByHand -> Column(modifier = Modifier.fillMaxWidth()) {
                album?.description?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("detail_description"))
                    Spacer(Modifier.height(12.dp))
                }
                if (album != null && album.tracks.isNotEmpty()) {
                    Text(text = "Tracklist", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    album.tracks.forEachIndexed { index, track ->
                        Text(
                            text = "${index + 1}. $track",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 4.dp).testTag("detail_user_track_$index")
                        )
                        album.trackArtists.getOrNull(index)?.let { artist ->
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("detail_user_track_artist_$index")
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Text(
                    text = "You added this album yourself, so MusicBrainz has no details for it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("detail_added_by_hand")
                )
            }
            is AlbumDetailState.Failed -> {
                Text("Couldn't load the details", style = MaterialTheme.typography.bodyLarge)
                if (state.reason != null) {
                    Text(
                        state.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("detail_failure_reason")
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRetry, modifier = Modifier.testTag("detail_retry")) {
                    Text("Try again")
                }
            }
            is AlbumDetailState.Loaded -> LoadedDetails(
                state, onSelectPressing, myPressingId = album?.takeIf { it.owned }?.myPressingId,
                suggestTrackArtists = suggestTrackArtists, onSetTrackArtist = onSetTrackArtist
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoadedDetails(
    state: AlbumDetailState.Loaded,
    onSelectPressing: (String) -> Unit,
    myPressingId: String? = null,
    suggestTrackArtists: (suspend (String) -> List<ArtistSuggestion>)? = null,
    onSetTrackArtist: (Int, Int, String, PickedArtist?) -> Unit = { _, _, _, _ -> }
) {
    var editingArtists by rememberSaveable { mutableStateOf(false) }
    // The track being given an artist: its disc, place on the disc and the track.
    var picking by remember { mutableStateOf<Triple<Int, Int, Track>?>(null) }
    val details = state.details
    if (!details.hasContent) {
        Text(
            text = "MusicBrainz has no details for this album yet",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("detail_empty")
        )
        return
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        details.firstReleaseDate?.let {
            Text(
                text = "First released $it",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
        }
        details.rating?.let {
            Text(
                text = "Rating ${it.text()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("detail_rating")
            )
            Spacer(Modifier.height(8.dp))
        }

        val label = listOfNotNull(details.label, details.catalogNumber).joinToString(", ")
        InfoRow("Released", details.releaseDate)
        InfoRow("Country", details.country?.let { CountryNames.of(it) })
        InfoRow("Label", label.ifEmpty { null })
        InfoRow("Format", details.format)

        if (details.genres.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                details.genres.forEach { genre ->
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .testTag("genre_chip")
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        val multipleDiscs = details.discs.size > 1
        // A name under every track of an album by one artist would only be noise, so names show when the tracks differ.
        val showTrackArtists = editingArtists || details.discs.flatMap { it.tracks }.mapNotNull { it.artistName }.distinct().size > 1
        if (suggestTrackArtists != null && details.discs.any { it.tracks.isNotEmpty() }) {
            TextButton(onClick = { editingArtists = !editingArtists }, modifier = Modifier.testTag("track_artists_edit")) {
                Text(if (editingArtists) "Done editing artists" else "Edit track artists")
            }
        }
        details.discs.forEachIndexed { index, disc ->
            TrackSections.of(disc, multipleDiscs, index + 1).forEach { section ->
                SectionHeader(section)
                section.tracks.forEach { track ->
                    val place = disc.tracks.indexOfFirst { it === track }.coerceAtLeast(0)
                    Row(
                        modifier = Modifier
                            .testTag("track_row")
                            .fillMaxWidth()
                            .then(if (editingArtists) Modifier.clickable { picking = Triple(index, place, track) } else Modifier)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = track.number.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(36.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = track.title, style = MaterialTheme.typography.bodyLarge)
                            if (showTrackArtists && (track.artistName != null || editingArtists)) {
                                Text(
                                    text = track.artistName ?: "Tap to choose the artist",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("track_artist")
                                )
                            }
                        }
                        track.lengthText()?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("track_length")
                            )
                        }
                    }
                }
            }
        }

        picking?.let { (discIndex, trackIndex, track) ->
            TrackArtistDialog(
                trackTitle = track.title,
                suggest = suggestTrackArtists ?: { emptyList() },
                onPick = { artist ->
                    onSetTrackArtist(discIndex, trackIndex, track.title, artist)
                    picking = null
                },
                onCancel = { picking = null },
                onReset = if (track.artistName != null) {
                    {
                        onSetTrackArtist(discIndex, trackIndex, track.title, null)
                        picking = null
                    }
                } else {
                    null
                }
            )
        }

        // With one pressing there is nothing to choose between.
        if (details.pressings.size > 1) {
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Pressings",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Tap one to see its tracks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.switchFailed) {
                Text(
                    text = "Couldn't load that pressing",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp).testTag("pressing_failed")
                )
            }
            Spacer(Modifier.height(8.dp))
            details.pressings.forEach { pressing ->
                PressingRow(
                    pressing = pressing,
                    shown = pressing.releaseId == details.pressingId,
                    mine = pressing.releaseId == myPressingId,
                    loading = pressing.releaseId == state.switchingTo,
                    canChoose = state.switchingTo == null,
                    onChoose = { onSelectPressing(pressing.releaseId) }
                )
            }
        }
    }
}

@Composable
private fun PressingRow(pressing: Pressing, shown: Boolean, mine: Boolean, loading: Boolean, canChoose: Boolean, onChoose: () -> Unit) {
    val container = if (shown) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val content = if (shown) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val id = pressing.releaseId

    val title = PressingSummary.title(pressing)
    val detail = PressingSummary.detail(pressing)

    Row(
        modifier = Modifier
            .testTag("pressing_row_$id")
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(enabled = !shown && canChoose, onClick = onChoose)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).testTag("pressing_row")) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = content,
                modifier = Modifier.testTag("pressing_title_$id")
            )
            detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = content,
                    modifier = Modifier.testTag("pressing_detail_$id")
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (loading) {
                RecordSpinner(modifier = Modifier.testTag("pressing_loading_$id"), size = 20.dp)
            } else if (shown) {
                Text(
                    text = "Showing",
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    modifier = Modifier.testTag("pressing_shown_$id")
                )
            }
            // The pressing the user chose as their own copy.
            if (mine) {
                Text(
                    text = "Mine",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (shown) content else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("pressing_mine_$id")
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(section: TrackSection) {
    Spacer(Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (section.title != null) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .testTag("track_section")
                    .weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        section.totalText()?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("section_total")
            )
        }
    }
}

@Composable
private fun InfoRow(name: String, value: String?) {
    if (value == null) return
    Row(
        modifier = Modifier
            .testTag("info_$name")
            .semantics(mergeDescendants = true) {}
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}
