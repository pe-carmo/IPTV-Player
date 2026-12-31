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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.pcarmo.iptvplayer.ui.components.ChannelItem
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
    onSelectContentTab: (ContentTab) -> Unit = {},
    onSelectSeriesEpisode: (SeriesEpisode) -> Unit = {},
    onDismissSeriesDialog: () -> Unit = {},
    onShowSettings: () -> Unit = {},
    onShowSavedPlaylists: () -> Unit = {},
    onRefreshPlaylist: () -> Unit = {},
    onBackToCategories: () -> Unit = {},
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
    val searchInputHeight = 58.dp
    val topBarHeight = if (isLandscape) searchInputHeight + 16.dp else 56.dp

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
        topBar = {
            Box(
                modifier =
                    Modifier
                        .height(topBarHeight)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
            ) {
                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.fillMaxHeight().padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
                        if (!isLandscape && uiState.selectedCategory != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    categorySearchQuery = ""
                                    onBackToCategories()
                                }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(id = R.string.back),
                                    )
                                }
                                Text(
                                    text = stringResource(id = R.string.app_name),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(id = R.string.app_name),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        if (isLandscape && uiState.channels.isNotEmpty()) {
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
                                        .height(searchInputHeight)
                                        .onFocusChanged { isSearchFocused = it.isFocused },
                                singleLine = true,
                                maxLines = 1,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { clearSearchFocus() }),
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxHeight().padding(end = 8.dp), contentAlignment = Alignment.CenterEnd) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            if (uiState.channels.isNotEmpty() || uiState.error != null) {
                                IconButton(
                                    onClick = {
                                        dismissSearchIfFocused()
                                        onRefreshPlaylist()
                                    },
                                    enabled = !uiState.isLoading,
                                    modifier = Modifier.tvFocusBorder(shape = CircleShape),
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = stringResource(id = R.string.refresh_playlist),
                                        tint =
                                            if (uiState.isLoading) {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    dismissSearchIfFocused()
                                    onShowSettings()
                                },
                                modifier =
                                    Modifier
                                        .height(36.dp)
                                        .padding(end = 4.dp)
                                        .tvFocusBorder(shape = RoundedCornerShape(8.dp)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    stringResource(id = R.string.settings),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (uiState.isXtreamPlaylist) {
                ContentTabBar(
                    selectedTab = uiState.selectedContentTab,
                    onSelectTab = { tab ->
                        dismissSearchIfFocused()
                        categorySearchQuery = ""
                        onSelectContentTab(tab)
                    },
                )
            }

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
                        uiState.selectedCategory == IPTVViewModel.CATEGORY_FAVORITES ||
                            uiState.selectedCategory == IPTVViewModel.CATEGORY_RECENT
                    val effectiveSelectedCategory =
                        when {
                            isSpecialSelection -> uiState.selectedCategory
                            uiState.selectedCategory != null && uiState.selectedCategory in channelsByCategory ->
                                uiState.selectedCategory
                            else -> filteredCategories.firstOrNull() ?: categories.firstOrNull()
                        }

                    val displayedChannels =
                        when {
                            isSearching -> globalMatchingChannels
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
                    val channelListState =
                        rememberLazyListState(
                            initialFirstVisibleItemIndex = uiState.channelListFirstVisibleIndex ?: 0,
                            initialFirstVisibleItemScrollOffset = uiState.channelListFirstVisibleScrollOffset ?: 0,
                        )
                    var previousCategory by remember { mutableStateOf(effectiveSelectedCategory) }
                    LaunchedEffect(effectiveSelectedCategory) {
                        if (previousCategory != effectiveSelectedCategory) {
                            previousCategory = effectiveSelectedCategory
                            channelListState.scrollToItem(0)
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                                LazyColumn(
                                    state = categoryListState,
                                    modifier =
                                        Modifier
                                            .weight(0.25f)
                                            .fillMaxHeight()
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (!isSearching) {
                                        item(key = "land_cat_favorites") {
                                            val isSelected = effectiveSelectedCategory == IPTVViewModel.CATEGORY_FAVORITES
                                            Surface(
                                                modifier =
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .tvFocusBorder(
                                                            shape = RoundedCornerShape(10.dp),
                                                            focusedColor = MaterialTheme.colorScheme.tertiary,
                                                            onFocused = {
                                                                if (effectiveSelectedCategory != IPTVViewModel.CATEGORY_FAVORITES) {
                                                                    onCategorySelect(IPTVViewModel.CATEGORY_FAVORITES)
                                                                }
                                                            },
                                                        ).clickable {
                                                            dismissSearchIfFocused()
                                                            onCategorySelect(IPTVViewModel.CATEGORY_FAVORITES)
                                                        },
                                                shape = RoundedCornerShape(10.dp),
                                                color =
                                                    if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                                    },
                                                tonalElevation = if (isSelected) 4.dp else 0.dp,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Star,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint =
                                                            if (isSelected) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.primary
                                                            },
                                                    )
                                                    val favLabel = stringResource(id = R.string.favorites)
                                                    Text(
                                                        text = "$favLabel (${uiState.favoriteChannels.size})",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color =
                                                            if (isSelected) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSecondaryContainer
                                                            },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }

                                        item(key = "land_cat_recent") {
                                            val isSelected = effectiveSelectedCategory == IPTVViewModel.CATEGORY_RECENT
                                            Surface(
                                                modifier =
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .tvFocusBorder(
                                                            shape = RoundedCornerShape(10.dp),
                                                            focusedColor = MaterialTheme.colorScheme.tertiary,
                                                            onFocused = {
                                                                if (effectiveSelectedCategory != IPTVViewModel.CATEGORY_RECENT) {
                                                                    onCategorySelect(IPTVViewModel.CATEGORY_RECENT)
                                                                }
                                                            },
                                                        ).clickable {
                                                            dismissSearchIfFocused()
                                                            onCategorySelect(IPTVViewModel.CATEGORY_RECENT)
                                                        },
                                                shape = RoundedCornerShape(10.dp),
                                                color =
                                                    if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                                    },
                                                tonalElevation = if (isSelected) 4.dp else 0.dp,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint =
                                                            if (isSelected) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.primary
                                                            },
                                                    )
                                                    val recentLabel = stringResource(id = R.string.recent)
                                                    Text(
                                                        text = "$recentLabel (${uiState.recentChannels.size})",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color =
                                                            if (isSelected) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSecondaryContainer
                                                            },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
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
                                            Surface(
                                                modifier =
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .tvFocusBorder(
                                                            shape = RoundedCornerShape(10.dp),
                                                            focusedColor = MaterialTheme.colorScheme.tertiary,
                                                            onFocused = {
                                                                if (!isSearching && effectiveSelectedCategory != category) {
                                                                    onCategorySelect(category)
                                                                }
                                                            },
                                                        ).clickable {
                                                            dismissSearchIfFocused()
                                                            if (isSearching) {
                                                                categorySearchQuery = ""
                                                            }
                                                            onCategorySelect(category)
                                                        },
                                                shape = RoundedCornerShape(10.dp),
                                                color =
                                                    if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                    },
                                                tonalElevation = if (isSelected) 4.dp else 0.dp,
                                            ) {
                                                Text(
                                                    text = category,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color =
                                                        if (isSelected) {
                                                            MaterialTheme.colorScheme.onPrimary
                                                        } else {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        },
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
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
                                        .weight(0.75f)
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
                                        LazyColumn(
                                            state = channelListState,
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                            contentPadding = PaddingValues(vertical = 4.dp),
                                        ) {
                                            itemsIndexed(
                                                items = displayedChannels,
                                                key = { index, ch -> "land_ch_${index}_${ch.url}" },
                                                contentType = { _, _ -> "channel" },
                                            ) { _, channel ->
                                                ChannelItem(
                                                    channel = channel,
                                                    onChannelClick = {
                                                        dismissSearchIfFocused()
                                                        onSaveScroll(
                                                            channelListState.firstVisibleItemIndex,
                                                            channelListState.firstVisibleItemScrollOffset,
                                                        )
                                                        onChannelClick(channel)
                                                    },
                                                    modifier = Modifier.fillMaxWidth().height(84.dp),
                                                    compact = true,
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

                    val gridState =
                        rememberLazyGridState(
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
                        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!isSearching) {
                                    item(key = "cat_favorites", contentType = "special_category") {
                                        Card(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(64.dp)
                                                    .tvFocusBorder(shape = RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        onSaveScroll(
                                                            gridState.firstVisibleItemIndex,
                                                            gridState.firstVisibleItemScrollOffset,
                                                        )
                                                        onCategorySelect(IPTVViewModel.CATEGORY_FAVORITES)
                                                    },
                                            colors =
                                                CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                ),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Star,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                val favLabel = stringResource(id = R.string.favorites)
                                                Text(
                                                    text = "$favLabel (${uiState.favoriteChannels.size})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    item(key = "cat_recent", contentType = "special_category") {
                                        Card(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(64.dp)
                                                    .tvFocusBorder(shape = RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        onSaveScroll(
                                                            gridState.firstVisibleItemIndex,
                                                            gridState.firstVisibleItemScrollOffset,
                                                        )
                                                        onCategorySelect(IPTVViewModel.CATEGORY_RECENT)
                                                    },
                                            colors =
                                                CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                ),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                val recentLabel = stringResource(id = R.string.recent)
                                                Text(
                                                    text = "$recentLabel (${uiState.recentChannels.size})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isSearching && filteredCategories.isNotEmpty()) {
                                    item(
                                        key = "header_categories",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "header",
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.categories_section, filteredCategories.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                        )
                                    }
                                }

                                items(filteredCategories, key = { "cat_$it" }, contentType = { "category" }) { category ->
                                    Card(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(64.dp)
                                                .tvFocusBorder(shape = RoundedCornerShape(12.dp))
                                                .clickable {
                                                    onSaveScroll(
                                                        gridState.firstVisibleItemIndex,
                                                        gridState.firstVisibleItemScrollOffset,
                                                    )
                                                    onCategorySelect(category)
                                                },
                                        colors =
                                            CardDefaults.cardColors(
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            ),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxSize().padding(8.dp),
                                        ) {
                                            Text(
                                                text = category,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }

                                if (isSearching && globalMatchingChannels.isNotEmpty()) {
                                    item(
                                        key = "header_channels",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "header",
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.channels_section, globalMatchingChannels.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                                        )
                                    }

                                    itemsIndexed(
                                        items = globalMatchingChannels,
                                        key = { index, ch -> "global_ch_${index}_${ch.url}" },
                                        span = { _, _ -> GridItemSpan(maxLineSpan) },
                                        contentType = { _, _ -> "channel" },
                                    ) { _, channel ->
                                        ChannelItem(
                                            channel = channel,
                                            onChannelClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    gridState.firstVisibleItemIndex,
                                                    gridState.firstVisibleItemScrollOffset,
                                                )
                                                onChannelClick(channel)
                                            },
                                            modifier = Modifier.fillMaxWidth().height(88.dp),
                                            compact = false,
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
                                    Button(onClick = onRefreshPlaylist) {
                                        Text(stringResource(id = R.string.retry))
                                    }
                                    OutlinedButton(onClick = onShowSavedPlaylists) {
                                        Text(stringResource(id = R.string.playlists))
                                    }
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
                                Button(
                                    onClick = onShowSavedPlaylists,
                                    modifier = Modifier.padding(top = 16.dp),
                                ) { Text(stringResource(id = R.string.playlists)) }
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
                                        ChannelItem(
                                            channel = channel,
                                            onChannelClick = {
                                                dismissSearchIfFocused()
                                                onSaveScroll(
                                                    listState.firstVisibleItemIndex,
                                                    listState.firstVisibleItemScrollOffset,
                                                )
                                                onChannelClick(channel)
                                            },
                                            modifier = Modifier.fillMaxWidth().height(88.dp),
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
private fun ContentTabBar(
    selectedTab: ContentTab,
    onSelectTab: (ContentTab) -> Unit,
) {
    val tabs =
        listOf(
            ContentTab.LIVE to stringResource(id = R.string.tab_live),
            ContentTab.MOVIES to stringResource(id = R.string.tab_movies),
            ContentTab.SERIES to stringResource(id = R.string.tab_series),
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { (tab, label) ->
            val isSelected = tab == selectedTab
            Surface(
                modifier =
                    Modifier
                        .weight(1f)
                        .tvFocusBorder(shape = RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) },
                shape = RoundedCornerShape(10.dp),
                color =
                    if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color =
                            if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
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
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusBorder(shape = RoundedCornerShape(8.dp)),
            ) {
                Text(stringResource(id = R.string.close))
            }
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
