package com.pcarmo.iptvplayer.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.SeriesEpisode
import com.pcarmo.iptvplayer.ui.components.AppPrimaryButton
import com.pcarmo.iptvplayer.ui.components.AppSecondaryButton
import com.pcarmo.iptvplayer.ui.components.ChannelGridCard
import com.pcarmo.iptvplayer.ui.components.ChannelItem
import com.pcarmo.iptvplayer.ui.components.ChannelListRow
import com.pcarmo.iptvplayer.ui.components.tvFocusBorder
import com.pcarmo.iptvplayer.util.FunFacts
import com.pcarmo.iptvplayer.util.FuzzySearch
import com.pcarmo.iptvplayer.viewmodel.ContentTab
import com.pcarmo.iptvplayer.viewmodel.IPTVUiState
import com.pcarmo.iptvplayer.viewmodel.IPTVViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChannelListScreen(
    uiState: IPTVUiState,
    onChannelClick: (Channel) -> Unit,
    onSaveScroll: (firstVisibleIndex: Int, firstVisibleScrollOffset: Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onToggleFavorite: (Channel) -> Unit = {},
    onRequestEpg: (Channel) -> Unit = {},
    onSelectSeriesEpisode: (SeriesEpisode) -> Unit = {},
    onDismissSeriesDialog: () -> Unit = {},
    onShowSavedPlaylists: () -> Unit = {},
    onRefreshPlaylist: () -> Unit = {},
    onBackToCategories: () -> Unit = {},
    onBackToHome: () -> Unit = {},
) {
    var categorySearchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var wasImeVisible by remember { mutableStateOf(false) }

    fun clearSearchFocus() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun dismissSearchIfFocused() {
        if (isSearchFocused) {
            clearSearchFocus()
        }
    }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isSearchFocused) {
            focusManager.clearFocus()
        }
        wasImeVisible = isImeVisible
    }

    BackHandler(enabled = isSearchFocused) {
        clearSearchFocus()
    }

    val topbarConfig = LocalConfiguration.current
    val isLandscape = topbarConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
    val useLandscapeSplit = isLandscape && uiState.channels.isNotEmpty() && uiState.error == null
    val topBarHeight = 56.dp
    val sectionTitle =
        when (uiState.selectedContentTab) {
            ContentTab.LIVE -> stringResource(id = R.string.tab_live)
            ContentTab.MOVIES -> stringResource(id = R.string.tab_movies)
            ContentTab.SERIES -> stringResource(id = R.string.tab_series)
        }

    val lastAutoRefreshError = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uiState.error) {
        val err = uiState.error
        if (!err.isNullOrBlank() && err.contains("458") && lastAutoRefreshError.value != err) {
            lastAutoRefreshError.value = err
            onRefreshPlaylist()
        }
    }

    Scaffold(
        modifier =
            Modifier.pointerInput(Unit) {
                detectTapGestures(onTap = { clearSearchFocus() })
            },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (!useLandscapeSplit) {
                Box(
                    modifier =
                        Modifier
                            .height(topBarHeight)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background),
                ) {
                    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier.fillMaxHeight().padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    dismissSearchIfFocused()
                                    categorySearchQuery = ""
                                    if (!isLandscape && uiState.selectedCategory != null) {
                                        onBackToCategories()
                                    } else {
                                        onBackToHome()
                                    }
                                },
                                modifier = Modifier.tvFocusBorder(shape = CircleShape),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(id = R.string.back),
                                )
                            }
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (uiState.channels.isNotEmpty()) {
                val categories =
                    remember(uiState.channels) {
                        val seenCategories = mutableSetOf<String>()
                        uiState.channels.mapNotNull { channel ->
                            if (channel.group.isNotBlank() && seenCategories.add(channel.group)) {
                                channel.group
                            } else {
                                null
                            }
                        }
                    }

                val channelsByCategory =
                    remember(uiState.channels) {
                        uiState.channels.groupBy { it.group }
                    }

                val searchResults by
                    produceState(
                        initialValue = Pair(categories, emptyList<Channel>()),
                        key1 = categories,
                        key2 = uiState.channels,
                        key3 = categorySearchQuery,
                    ) {
                        val trimmed = categorySearchQuery.trim()
                        if (trimmed.isEmpty()) {
                            value = Pair(categories, emptyList())
                        } else {
                            delay(100L)
                            value =
                                withContext(Dispatchers.Default) {
                                    val matchedCats = FuzzySearch.search(trimmed, categories, { it })
                                    val matchedChannels =
                                        FuzzySearch.search(
                                            query = trimmed,
                                            items = uiState.channels,
                                            selector = { it.name },
                                            limit = 150,
                                        )
                                    Pair(matchedCats, matchedChannels)
                                }
                        }
                    }
                val filteredCategories = searchResults.first
                val globalMatchingChannels = searchResults.second
                val isSearching = categorySearchQuery.isNotBlank()

                if (isLandscape && uiState.error == null) {
                    val isSpecialSelection =
                        uiState.selectedCategory == "All" ||
                            uiState.selectedCategory == IPTVViewModel.CATEGORY_FAVORITES ||
                            uiState.selectedCategory == IPTVViewModel.CATEGORY_RECENT
                    val effectiveSelectedCategory =
                        when {
                            isSpecialSelection -> uiState.selectedCategory
                            uiState.selectedCategory != null && uiState.selectedCategory in channelsByCategory ->
                                uiState.selectedCategory
                            else -> filteredCategories.firstOrNull() ?: categories.firstOrNull() ?: "All"
                        }

                    val displayedChannels =
                        when {
                            isSearching -> globalMatchingChannels
                            effectiveSelectedCategory == "All" -> uiState.channels
                            effectiveSelectedCategory == IPTVViewModel.CATEGORY_FAVORITES -> uiState.favoriteChannels
                            effectiveSelectedCategory == IPTVViewModel.CATEGORY_RECENT -> uiState.recentChannels
                            effectiveSelectedCategory != null -> channelsByCategory[effectiveSelectedCategory].orEmpty()
                            else -> uiState.channels
                        }

                    val emptyRightMessage =
                        when {
                            isSearching -> stringResource(id = R.string.no_channels_match_in_category)
                            effectiveSelectedCategory == IPTVViewModel.CATEGORY_FAVORITES ->
                                stringResource(id = R.string.no_favorite_channels)
                            effectiveSelectedCategory == IPTVViewModel.CATEGORY_RECENT ->
                                stringResource(id = R.string.no_recent_channels)
                            else -> stringResource(id = R.string.no_channels_match_in_category)
                        }

                    val categoryListState = rememberLazyListState()
                    val channelGridState =
                        rememberLazyGridState(
                            initialFirstVisibleItemIndex = uiState.channelListFirstVisibleIndex ?: 0,
                            initialFirstVisibleItemScrollOffset = uiState.channelListFirstVisibleScrollOffset ?: 0,
                        )
                    var previousCategory by remember { mutableStateOf(effectiveSelectedCategory) }
                    LaunchedEffect(effectiveSelectedCategory) {
                        if (previousCategory != effectiveSelectedCategory) {
                            previousCategory = effectiveSelectedCategory
                            channelGridState.scrollToItem(0)
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier =
                                    Modifier
                                        .weight(0.34f)
                                        .fillMaxHeight(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    IconButton(
                                        onClick = {
                                            dismissSearchIfFocused()
                                            categorySearchQuery = ""
                                            onBackToHome()
                                        },
                                        modifier = Modifier.size(36.dp).tvFocusBorder(shape = CircleShape),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(id = R.string.back),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    Surface(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .height(36.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border =
                                            BorderStroke(
                                                width = if (isSearchFocused) 2.dp else 1.dp,
                                                color =
                                                    if (isSearchFocused) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                                    },
                                            ),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.Search,
                                                contentDescription = stringResource(id = R.string.search),
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                if (categorySearchQuery.isEmpty()) {
                                                    Text(
                                                        text = stringResource(id = R.string.search),
                                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                BasicTextField(
                                                    value = categorySearchQuery,
                                                    onValueChange = { categorySearchQuery = it },
                                                    singleLine = true,
                                                    textStyle =
                                                        MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                        ),
                                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                    keyboardActions = KeyboardActions(onSearch = { clearSearchFocus() }),
                                                    modifier =
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .onFocusChanged { isSearchFocused = it.isFocused },
                                                )
                                            }
                                            if (categorySearchQuery.isNotEmpty()) {
                                                IconButton(
                                                    onClick = { categorySearchQuery = "" },
                                                    modifier = Modifier.size(24.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = stringResource(id = R.string.clear_search),
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                                CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                                    LazyColumn(
                                        state = categoryListState,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                    ) {
                                        if (!isSearching) {
                                            item(key = "land_cat_all") {
                                                val isSelected = effectiveSelectedCategory == "All"
                                                LandscapeCategoryRow(
                                                    label = stringResource(id = R.string.all_channels),
                                                    count = uiState.channels.size,
                                                    isSelected = isSelected,
                                                    onFocused = {
                                                        if (effectiveSelectedCategory != "All") {
                                                            onCategorySelect("All")
                                                        }
                                                    },
                                                    onClick = {
                                                        dismissSearchIfFocused()
                                                        onCategorySelect("All")
                                                    },
                                                )
                                            }

                                            item(key = "land_cat_favorites") {
                                                val isSelected = effectiveSelectedCategory == IPTVViewModel.CATEGORY_FAVORITES
                                                LandscapeCategoryRow(
                                                    label = stringResource(id = R.string.favorites),
                                                    count = uiState.favoriteChannels.size,
                                                    isSelected = isSelected,
                                                    onFocused = {
                                                        if (effectiveSelectedCategory != IPTVViewModel.CATEGORY_FAVORITES) {
                                                            onCategorySelect(IPTVViewModel.CATEGORY_FAVORITES)
                                                        }
                                                    },
                                                    onClick = {
                                                        dismissSearchIfFocused()
                                                        onCategorySelect(IPTVViewModel.CATEGORY_FAVORITES)
                                                    },
                                                )
                                            }

                                            item(key = "land_cat_recent") {
                                                val isSelected = effectiveSelectedCategory == IPTVViewModel.CATEGORY_RECENT
                                                LandscapeCategoryRow(
                                                    label = stringResource(id = R.string.recent),
                                                    count = uiState.recentChannels.size,
                                                    isSelected = isSelected,
                                                    onFocused = {
                                                        if (effectiveSelectedCategory != IPTVViewModel.CATEGORY_RECENT) {
                                                            onCategorySelect(IPTVViewModel.CATEGORY_RECENT)
                                                        }
                                                    },
                                                    onClick = {
                                                        dismissSearchIfFocused()
                                                        onCategorySelect(IPTVViewModel.CATEGORY_RECENT)
                                                    },
                                                )
                                            }
                                        }

                                        if (filteredCategories.isEmpty()) {
                                            item(key = "no_categories") {
                                                Box(
                                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = stringResource(id = R.string.no_categories_match),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                        textAlign = TextAlign.Center,
                                                    )
                                                }
                                            }
                                        } else {
                                            items(filteredCategories, key = { "land_cat_$it" }) { category ->
                                                val isSelected = !isSearching && category == effectiveSelectedCategory
                                                LandscapeCategoryRow(
                                                    label = category,
                                                    count = channelsByCategory[category]?.size ?: 0,
                                                    isSelected = isSelected,
                                                    onFocused = {
                                                        if (!isSearching && effectiveSelectedCategory != category) {
                                                            onCategorySelect(category)
                                                        }
                                                    },
                                                    onClick = {
                                                        dismissSearchIfFocused()
                                                        if (isSearching) {
                                                            categorySearchQuery = ""
                                                        }
                                                        onCategorySelect(category)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            VerticalDivider(
                                modifier = Modifier.fillMaxHeight(),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )

                            Box(
                                modifier =
                                    Modifier
                                        .weight(0.66f)
                                        .fillMaxHeight(),
                            ) {
                                if (displayedChannels.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = emptyRightMessage,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                        )
                                    }
                                } else {
                                    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                                        LazyVerticalGrid(
                                            state = channelGridState,
                                            columns = GridCells.Adaptive(minSize = 104.dp),
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                            contentPadding = PaddingValues(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            itemsIndexed(
                                                items = displayedChannels,
                                                key = { index, ch -> "land_ch_${index}_${ch.url}" },
                                                contentType = { _, _ -> "channel" },
                                            ) { _, channel ->
                                                LaunchedEffect(channel.id) {
                                                    onRequestEpg(channel)
                                                }
                                                ChannelGridCard(
                                                    channel = channel,
                                                    onChannelClick = {
                                                        dismissSearchIfFocused()
                                                        onSaveScroll(
                                                            channelGridState.firstVisibleItemIndex,
                                                            channelGridState.firstVisibleItemScrollOffset,
                                                        )
                                                        onChannelClick(channel)
                                                    },
                                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                                    epg = uiState.epgByChannelId[channel.id.lowercase()],
                                                    onToggleFavorite = onToggleFavorite,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.isLoading && (uiState.channels.isNotEmpty() || uiState.loadingStatus.isNotBlank())) {
                            LoadingOverlay(
                                status = uiState.loadingStatus,
                                progress = uiState.loadingProgress,
                                hasContent = uiState.channels.isNotEmpty(),
                            )
                        }
                    }
                    return@Column
                }

                if (uiState.selectedCategory == null) {
                    OutlinedTextField(
                        value = categorySearchQuery,
                        onValueChange = { categorySearchQuery = it },
                        label = {
                            Text(
                                stringResource(id = R.string.search_categories),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = stringResource(id = R.string.search),
                            )
                        },
                        trailingIcon =
                            if (categorySearchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { categorySearchQuery = "" }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(id = R.string.clear_search),
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                .height(58.dp)
                                .onFocusChanged { isSearchFocused = it.isFocused },
                        singleLine = true,
                        maxLines = 1,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { clearSearchFocus() }),
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    val portraitListState =
                        rememberLazyListState(
                            initialFirstVisibleItemIndex = uiState.channelListFirstVisibleIndex ?: 0,
                            initialFirstVisibleItemScrollOffset = uiState.channelListFirstVisibleScrollOffset ?: 0,
                        )

                    if (isSearching && filteredCategories.isEmpty() && globalMatchingChannels.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(id = R.string.no_categories_match),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        }
                    } else {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                            LazyColumn(
                                state = portraitListState,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (!isSearching) {
                                    item(key = "cat_all", contentType = "special_category") {
                                        LandscapeCategoryRow(
                                            label = stringResource(id = R.string.all_channels),
                                            count = uiState.channels.size,
                                            isSelected = false,
                                            onFocused = {},
                                            onClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    portraitListState.firstVisibleItemIndex,
                                                    portraitListState.firstVisibleItemScrollOffset,
                                                )
                                                onCategorySelect("All")
                                            },
                                        )
                                    }

                                    item(key = "cat_favorites", contentType = "special_category") {
                                        LandscapeCategoryRow(
                                            label = stringResource(id = R.string.favorites),
                                            count = uiState.favoriteChannels.size,
                                            isSelected = false,
                                            onFocused = {},
                                            onClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    portraitListState.firstVisibleItemIndex,
                                                    portraitListState.firstVisibleItemScrollOffset,
                                                )
                                                onCategorySelect(IPTVViewModel.CATEGORY_FAVORITES)
                                            },
                                        )
                                    }

                                    item(key = "cat_recent", contentType = "special_category") {
                                        LandscapeCategoryRow(
                                            label = stringResource(id = R.string.recent),
                                            count = uiState.recentChannels.size,
                                            isSelected = false,
                                            onFocused = {},
                                            onClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    portraitListState.firstVisibleItemIndex,
                                                    portraitListState.firstVisibleItemScrollOffset,
                                                )
                                                onCategorySelect(IPTVViewModel.CATEGORY_RECENT)
                                            },
                                        )
                                    }
                                }

                                if (isSearching && filteredCategories.isNotEmpty()) {
                                    item(
                                        key = "header_categories",
                                        contentType = "header",
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.categories_section, filteredCategories.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }

                                items(filteredCategories, key = { "cat_$it" }, contentType = { "category" }) { category ->
                                    LandscapeCategoryRow(
                                        label = category,
                                        count = channelsByCategory[category]?.size ?: 0,
                                        isSelected = false,
                                        onFocused = {},
                                        onClick = {
                                            dismissSearchIfFocused()
                                            onSaveScroll(
                                                portraitListState.firstVisibleItemIndex,
                                                portraitListState.firstVisibleItemScrollOffset,
                                            )
                                            onCategorySelect(category)
                                        },
                                    )
                                }

                                if (isSearching && globalMatchingChannels.isNotEmpty()) {
                                    item(
                                        key = "header_channels",
                                        contentType = "header",
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.channels_section, globalMatchingChannels.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                                        )
                                    }

                                    itemsIndexed(
                                        items = globalMatchingChannels,
                                        key = { index, ch -> "global_ch_${index}_${ch.url}" },
                                        contentType = { _, _ -> "channel" },
                                    ) { _, channel ->
                                        LaunchedEffect(channel.id) {
                                            onRequestEpg(channel)
                                        }
                                        ChannelListRow(
                                            channel = channel,
                                            onChannelClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    portraitListState.firstVisibleItemIndex,
                                                    portraitListState.firstVisibleItemScrollOffset,
                                                )
                                                onChannelClick(channel)
                                            },
                                            epg = uiState.epgByChannelId[channel.id.lowercase()],
                                            onToggleFavorite = onToggleFavorite,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            label = {
                                Text(
                                    stringResource(id = R.string.search_channels),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = stringResource(id = R.string.search),
                                )
                            },
                            trailingIcon =
                                if (uiState.searchQuery.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { onSearchQueryChange("") }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(id = R.string.clear_search),
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .onFocusChanged { isSearchFocused = it.isFocused },
                            singleLine = true,
                            maxLines = 1,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { clearSearchFocus() }),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    uiState.error != null -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.error),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = uiState.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    AppPrimaryButton(
                                        text = stringResource(id = R.string.retry),
                                        onClick = onRefreshPlaylist,
                                    )
                                    AppSecondaryButton(
                                        text = stringResource(id = R.string.playlists),
                                        onClick = onShowSavedPlaylists,
                                    )
                                }
                            }
                        }
                    }
                    uiState.channels.isEmpty() && !uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(id = R.string.no_channels_loaded),
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(
                                    text = stringResource(id = R.string.add_and_load_playlist),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                AppPrimaryButton(
                                    text = stringResource(id = R.string.playlists),
                                    onClick = onShowSavedPlaylists,
                                    modifier = Modifier.padding(top = 16.dp),
                                )
                            }
                        }
                    }
                    uiState.selectedCategory != null -> {
                        val filteredChannels = uiState.filteredChannels
                        if (filteredChannels.isEmpty()) {
                            val emptyMessage =
                                when {
                                    uiState.searchQuery.isNotBlank() ->
                                        stringResource(id = R.string.no_channels_match_in_category)
                                    uiState.selectedCategory == IPTVViewModel.CATEGORY_FAVORITES ->
                                        stringResource(id = R.string.no_favorite_channels)
                                    uiState.selectedCategory == IPTVViewModel.CATEGORY_RECENT ->
                                        stringResource(id = R.string.no_recent_channels)
                                    else -> stringResource(id = R.string.no_channels_match_in_category)
                                }
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) { Text(emptyMessage) }
                        } else {
                            val listState =
                                rememberLazyListState(
                                    initialFirstVisibleItemIndex = uiState.channelListFirstVisibleIndex ?: 0,
                                    initialFirstVisibleItemScrollOffset = uiState.channelListFirstVisibleScrollOffset ?: 0,
                                )

                            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                                LazyColumn(state = listState) {
                                    itemsIndexed(
                                        items = filteredChannels,
                                        key = { index, ch -> "${index}_${ch.url}" },
                                        contentType = { _, _ -> "channel" },
                                    ) { _, channel ->
                                        LaunchedEffect(channel.id) {
                                            onRequestEpg(channel)
                                        }
                                        ChannelListRow(
                                            channel = channel,
                                            onChannelClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    listState.firstVisibleItemIndex,
                                                    listState.firstVisibleItemScrollOffset,
                                                )
                                                onChannelClick(channel)
                                            },
                                            epg = uiState.epgByChannelId[channel.id.lowercase()],
                                            onToggleFavorite = onToggleFavorite,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.isLoading && (uiState.channels.isNotEmpty() || uiState.loadingStatus.isNotBlank())) {
                    LoadingOverlay(
                        status = uiState.loadingStatus,
                        progress = uiState.loadingProgress,
                        hasContent = uiState.channels.isNotEmpty(),
                    )
                }

                if (uiState.isLoading && uiState.channels.isEmpty()) {
                    EnhancedLoadingScreen(
                        status = uiState.loadingStatus,
                        progress = uiState.loadingProgress,
                    )
                }
            }
        }
    }

    uiState.selectedSeries?.let { series ->
        SeriesEpisodesDialog(
            seriesName = series.name,
            episodes = uiState.seriesEpisodes,
            isLoading = uiState.isLoadingEpisodes,
            onSelectEpisode = onSelectSeriesEpisode,
            onDismiss = onDismissSeriesDialog,
        )
    }
}

@Composable
private fun LandscapeCategoryRow(
    label: String,
    count: Int,
    isSelected: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                    ).tvFocusBorder(
                        shape = RoundedCornerShape(4.dp),
                        borderWidth = 2.dp,
                        focusedColor = MaterialTheme.colorScheme.tertiary,
                        onFocused = onFocused,
                    ).clickable(onClick = onClick)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }
}

@Composable
private fun SeriesEpisodesDialog(
    seriesName: String,
    episodes: List<SeriesEpisode>,
    isLoading: Boolean,
    onSelectEpisode: (SeriesEpisode) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = seriesName,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 380.dp),
            ) {
                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    episodes.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            Text(text = stringResource(id = R.string.no_episodes_found))
                        }
                    }
                    else -> {
                        val groupedBySeason = remember(episodes) { episodes.groupBy { it.season } }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            groupedBySeason.forEach { (season, seasonEpisodes) ->
                                item(key = "season_$season") {
                                    Text(
                                        text = stringResource(id = R.string.season_label, season),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                    )
                                }
                                items(seasonEpisodes, key = { "ep_${it.id}_${it.url}" }) { episode ->
                                    Surface(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .tvFocusBorder(shape = RoundedCornerShape(8.dp))
                                                .clickable { onSelectEpisode(episode) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                text = "E${episode.episodeNum.toString().padStart(2, '0')} • ${episode.title}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (episode.resumePositionMs > 0L) {
                                                Text(
                                                    text =
                                                        stringResource(
                                                            id = R.string.resume_from,
                                                            formatDurationMs(episode.resumePositionMs),
                                                        ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary,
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
        },
        confirmButton = {
            AppSecondaryButton(
                text = stringResource(id = R.string.close),
                onClick = onDismiss,
            )
        },
    )
}

private fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

@Composable
fun EnhancedLoadingScreen(
    status: String,
    progress: Float,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading")

    val rotation by
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(2000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "rotation",
        )

    val scale by
        infiniteTransition.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(1000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "scale",
        )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Card(
                modifier = Modifier.size(120.dp).scale(scale),
                shape = RoundedCornerShape(60.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(id = R.string.loading),
                        modifier = Modifier.size(48.dp).rotate(rotation),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (progress > 0f) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.width(200.dp).height(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                            strokeCap = ProgressIndicatorDefaults.LinearStrokeCap,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        )
                    }
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Text(
                    text = status.ifBlank { stringResource(id = R.string.loading_iptv_channels) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(0.8f),
                )

                val currentTip = remember { FunFacts.randomFact() }

                Text(
                    text = currentTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp).alpha(0.7f),
                )
            }
        }
    }
}

@Composable
fun LoadingOverlay(
    status: String,
    progress: Float,
    hasContent: Boolean,
) {
    if (hasContent) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (progress > 0f) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(24.dp),
                        color = ProgressIndicatorDefaults.circularColor,
                        strokeWidth = 3.dp,
                        trackColor = ProgressIndicatorDefaults.circularIndeterminateTrackColor,
                        strokeCap = ProgressIndicatorDefaults.CircularDeterminateStrokeCap,
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                }

                Text(
                    text = status.ifBlank { stringResource(id = R.string.loading_from_cache) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
