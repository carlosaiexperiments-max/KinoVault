package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.MovieItem
import com.example.ui.MovieCatalogMode
import com.example.ui.MoviesUiState
import com.example.ui.components.ErrorInlineBanner
import com.example.ui.components.PersonalUseBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.OnlineEmeraldContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealSecondary

private val archiveCategories = listOf(
    "feature_films" to "Populares",
    "scifi" to "Sci-Fi & Terror",
    "noir" to "Cine Noir",
    "comedy" to "Comedia",
    "animation" to "Animación",
    "silent" to "Cine Mudo",
)

@Composable
fun MoviesScreen(
    state: MoviesUiState,
    showPersonalBanner: Boolean,
    onDismissBanner: () -> Unit,
    onOpenNotice: () -> Unit,
    onModeChange: (MovieCatalogMode) -> Unit,
    onCategorySelect: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onMovieClick: (MovieItem) -> Unit,
    onOpenDirectUrl: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 152.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Banner
        item(span = { GridItemSpan(maxLineSpan) }) {
            CinemaHeroBanner(onOpenDirectUrl = onOpenDirectUrl)
        }

        // Personal Use Banner
        if (showPersonalBanner) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PersonalUseBanner(
                    onDismiss = onDismissBanner,
                    onLearnMore = onOpenNotice,
                )
            }
        }

        // Keyless Source Switch
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().testTag("movie_source_toggle"),
                ) {
                    MovieCatalogMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.mode == mode,
                            onClick = { onModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = MovieCatalogMode.entries.size,
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (mode == MovieCatalogMode.ARCHIVE) Icons.Rounded.Public else Icons.Rounded.Movie,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        ) {
                            Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            if (state.mode == MovieCatalogMode.ARCHIVE) "Buscar clásicos o dominio público..."
                            else "Buscar título en Cinemeta / IMDb..."
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Buscar") },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.query.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        onQueryChange("")
                                        onSearchSubmit()
                                    },
                                    modifier = Modifier.testTag("movies_search_clear_btn"),
                                ) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Limpiar búsqueda")
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        onSearchSubmit()
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("movies_search_input"),
                )

                // Source info hint
                Text(
                    text = if (state.mode == MovieCatalogMode.ARCHIVE) {
                        "Streams MP4 directos y descargables desde Internet Archive (sin API key)."
                    } else {
                        "Catálogo keyless Cinemeta / IMDb Suggest (solo metadatos). Enlaza con Archive o tu URL directa."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Category filter chips for Archive mode
        item(span = { GridItemSpan(maxLineSpan) }) {
            AnimatedVisibility(visible = state.mode == MovieCatalogMode.ARCHIVE) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(archiveCategories) { (key, label) ->
                        FilterChip(
                            selected = state.selectedCategory == key && state.query.isBlank(),
                            onClick = { onCategorySelect(key) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("category_chip_$key"),
                        )
                    }
                }
            }
        }

        if (state.error != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ErrorInlineBanner(message = state.error, onRetry = onSearchSubmit)
            }
        }

        if (state.isLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Consultando fuente pública keyless...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else if (state.items.isEmpty() && state.error == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Sin resultados para esta búsqueda",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Prueba otro título o cambia de fuente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(state.items, key = { it.id }) { movie ->
                MoviePosterCard(
                    movie = movie,
                    onClick = { onMovieClick(movie) },
                )
            }
        }
    }
}

@Composable
private fun CinemaHeroBanner(onOpenDirectUrl: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(24.dp)),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_cinema),
            contentDescription = "Sala de proyección KinoVault",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xF00B0D12),
                            Color(0xB80B0D12),
                            Color(0x330B0D12),
                        )
                    )
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            StatusPill(
                text = "KEYLESS • ON-DEVICE",
                containerColor = Color(0xCC1D2330),
                contentColor = AmberPrimary,
                dotColor = TealSecondary,
            )
            Column {
                Text(
                    text = "KinoVault",
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Cine abierto, metadatos sin clave y tus streams.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD1D7E2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AmberPrimary,
                    contentColor = Color(0xFF1C1100),
                    modifier = Modifier
                        .clickable(onClick = onOpenDirectUrl)
                        .testTag("hero_open_url_btn"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Abrir URL directa", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun MoviePosterCard(
    movie: MovieItem,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("movie_card_${movie.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = movie.posterUrl,
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xD90B0D12))
                            )
                        )
                )
                // Source/stream badge top-left
                StatusPill(
                    text = if (movie.hasDirectStream) "MP4 • PD" else "META",
                    containerColor = if (movie.hasDirectStream) OnlineEmeraldContainer.copy(alpha = 0.92f)
                    else TealContainer.copy(alpha = 0.92f),
                    contentColor = if (movie.hasDirectStream) OnlineEmerald else TealSecondary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                )
                if (movie.hasDirectStream) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC0B0D12),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducible",
                                tint = AmberPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (!movie.rating.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC0B0D12))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = null,
                            tint = AmberPrimary,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = movie.rating,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    minLines = 2,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = movie.year.ifBlank { "—" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = movie.source.label.substringBefore(' '),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
