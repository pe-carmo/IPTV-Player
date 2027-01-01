package com.pcarmo.iptvplayer.ui.screens

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.model.PlaylistConfig
import com.pcarmo.iptvplayer.server.PlaylistTransferServer
import com.pcarmo.iptvplayer.server.RemotePlaylistPayload
import com.pcarmo.iptvplayer.ui.components.AppPrimaryButton
import com.pcarmo.iptvplayer.ui.components.AppSecondaryButton
import com.pcarmo.iptvplayer.ui.components.AppTextField
import com.pcarmo.iptvplayer.ui.components.PlaylistExpirationLabel
import com.pcarmo.iptvplayer.ui.components.tvFocusBorder
import com.pcarmo.iptvplayer.util.QrCodeGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QrCardGradient = listOf(Color(0xFF0D3B2E), Color(0xFF156950), Color(0xFF22A07B))
private val XtreamCardGradient = listOf(Color(0xFF1F1449), Color(0xFF4527A0), Color(0xFF7B4FD6))
private val M3uCardGradient = listOf(Color(0xFF0B3C49), Color(0xFF0E6B7B), Color(0xFF1AA3B0))
private val SampleCardGradient = listOf(Color(0xFF4A1238), Color(0xFF9C275B), Color(0xFFD95B59))

private enum class PlaylistFormType {
    QR,
    XTREAM,
    M3U,
}

@Composable
fun SavedPlaylistsScreen(
    playlists: List<PlaylistConfig>,
    activePlaylistId: String?,
    loadingPlaylistId: String?,
    onAddXtream: (String, String, String, String) -> Unit,
    onAddM3U: (String, String, String) -> Unit,
    onUpdateXtream: (String, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onUpdateM3U: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onAddSamplePlaylist: () -> Unit,
    onValidateXtream: suspend (String, String, String) -> Boolean,
    onValidateM3U: suspend (String) -> Boolean,
    onSelectPlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    val m3uNameRequester = remember { FocusRequester() }
    val m3uUrlRequester = remember { FocusRequester() }
    val m3uEpgRequester = remember { FocusRequester() }
    val xNameRequester = remember { FocusRequester() }
    val xHostRequester = remember { FocusRequester() }
    val xUserRequester = remember { FocusRequester() }
    val xPassRequester = remember { FocusRequester() }

    var showAddPanel by remember { mutableStateOf(false) }
    var activeForm by remember { mutableStateOf<PlaylistFormType?>(null) }
    var editingPlaylistId by remember { mutableStateOf<String?>(null) }

    var m3uName by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var m3uEpgUrl by remember { mutableStateOf("") }
    var m3uHasError by remember { mutableStateOf(false) }
    var m3uValidating by remember { mutableStateOf(false) }

    var xtreamName by remember { mutableStateOf("") }
    var xtreamHost by remember { mutableStateOf("") }
    var xtreamUsername by remember { mutableStateOf("") }
    var xtreamPassword by remember { mutableStateOf("") }
    var xtreamHasError by remember { mutableStateOf(false) }
    var xtreamValidating by remember { mutableStateOf(false) }

    val defaultM3uName = stringResource(id = R.string.m3u_playlist)
    val defaultXtreamName = stringResource(id = R.string.xtream_playlist)
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var qrUrl by remember { mutableStateOf<String?>(null) }
    var qrBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var qrError by remember { mutableStateOf(false) }
    var qrReceiving by remember { mutableStateOf(false) }

    fun resetForms() {
        activeForm = null
        showAddPanel = false
        editingPlaylistId = null
        qrUrl = null
        qrBitmap = null
        qrError = false
        qrReceiving = false
        m3uName = ""
        m3uUrl = ""
        m3uEpgUrl = ""
        m3uHasError = false
        m3uValidating = false
        xtreamName = ""
        xtreamHost = ""
        xtreamUsername = ""
        xtreamPassword = ""
        xtreamHasError = false
        xtreamValidating = false
    }

    fun startEditing(playlist: PlaylistConfig) {
        if (editingPlaylistId == playlist.id) {
            resetForms()
            return
        }
        resetForms()
        editingPlaylistId = playlist.id
        if (playlist.type.equals("XTREAM", ignoreCase = true)) {
            activeForm = PlaylistFormType.XTREAM
            xtreamName = playlist.displayName
            xtreamHost = playlist.data
            xtreamUsername = playlist.username
            xtreamPassword = playlist.password
        } else {
            activeForm = PlaylistFormType.M3U
            m3uName = playlist.displayName
            m3uUrl = playlist.data
            m3uEpgUrl = playlist.epgUrl
        }
    }

    DisposableEffect(activeForm) {
        if (activeForm != PlaylistFormType.QR) {
            qrUrl = null
            qrBitmap = null
            qrError = false
            qrReceiving = false
            onDispose {}
        } else {
            val server =
                PlaylistTransferServer { payload ->
                    withContext(Dispatchers.Main) { qrReceiving = true }
                    val valid =
                        when (payload) {
                            is RemotePlaylistPayload.Xtream ->
                                onValidateXtream(payload.host, payload.username, payload.password)
                            is RemotePlaylistPayload.M3U ->
                                onValidateM3U(payload.url)
                        }
                    withContext(Dispatchers.Main) {
                        qrReceiving = false
                        if (valid) {
                            when (payload) {
                                is RemotePlaylistPayload.Xtream ->
                                    onAddXtream(
                                        payload.name.ifBlank { defaultXtreamName },
                                        payload.host,
                                        payload.username,
                                        payload.password,
                                    )
                                is RemotePlaylistPayload.M3U ->
                                    onAddM3U(
                                        payload.name.ifBlank { defaultM3uName },
                                        payload.url,
                                        payload.epgUrl,
                                    )
                            }
                            resetForms()
                        }
                    }
                    valid
                }
            val startedUrl = server.start(context, scope)
            if (startedUrl != null) {
                qrUrl = startedUrl
                qrBitmap = QrCodeGenerator.generate(startedUrl, sizePx = 512)
                qrError = false
            } else {
                qrUrl = null
                qrBitmap = null
                qrError = true
            }
            onDispose {
                server.stop()
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier =
                    Modifier
                        .height(56.dp)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(40.dp).tvFocusBorder(shape = CircleShape),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = R.string.back),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(id = R.string.saved_playlists),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (playlists.isNotEmpty()) {
                    if (showAddPanel) {
                        AppSecondaryButton(
                            text = stringResource(id = R.string.close),
                            icon = Icons.Default.Close,
                            onClick = { resetForms() },
                        )
                    } else {
                        AppPrimaryButton(
                            text = stringResource(id = R.string.add_playlist),
                            icon = Icons.Default.Add,
                            onClick = {
                                resetForms()
                                showAddPanel = true
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        val tileHeightLandscape by animateDpAsState(
            targetValue = if (activeForm != null) 78.dp else 142.dp,
            label = "tileHeightLand",
        )
        val tileHeightPortrait by animateDpAsState(
            targetValue = if (activeForm != null) 64.dp else 82.dp,
            label = "tileHeightPort",
        )

        @Composable
        fun InlinePlaylistForm() {
            AnimatedVisibility(
                visible = activeForm != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (activeForm) {
                            PlaylistFormType.QR -> {
                                if (qrError) {
                                    Text(
                                        text = stringResource(id = R.string.qr_no_wifi),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                } else {
                                    val bitmap = qrBitmap
                                    val urlText = qrUrl.orEmpty()
                                    if (isLandscape) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                                        ) {
                                            if (bitmap != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = Color.White,
                                                    modifier = Modifier.size(164.dp),
                                                ) {
                                                    Image(
                                                        bitmap = bitmap,
                                                        contentDescription = stringResource(id = R.string.qr_scan_title),
                                                        modifier = Modifier.fillMaxSize().padding(8.dp),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(id = R.string.qr_scan_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                Text(
                                                    text = stringResource(id = R.string.qr_scan_subtitle),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                ) {
                                                    Text(
                                                        text = urlText,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    Text(
                                                        text =
                                                            stringResource(
                                                                id =
                                                                    if (qrReceiving) {
                                                                        R.string.testing_connection
                                                                    } else {
                                                                        R.string.qr_waiting_for_phone
                                                                    },
                                                            ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                text = stringResource(id = R.string.qr_scan_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            if (bitmap != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = Color.White,
                                                    modifier = Modifier.size(180.dp),
                                                ) {
                                                    Image(
                                                        bitmap = bitmap,
                                                        contentDescription = stringResource(id = R.string.qr_scan_title),
                                                        modifier = Modifier.fillMaxSize().padding(8.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = urlText,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                textAlign = TextAlign.Center,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                Text(
                                                    text =
                                                        stringResource(
                                                            id =
                                                                if (qrReceiving) {
                                                                    R.string.testing_connection
                                                                } else {
                                                                    R.string.qr_waiting_for_phone
                                                                },
                                                        ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    AppSecondaryButton(
                                        text = stringResource(id = R.string.close),
                                        onClick = { resetForms() },
                                    )
                                }
                            }

                            PlaylistFormType.M3U -> {
                                Text(
                                    text =
                                        stringResource(
                                            id =
                                                if (editingPlaylistId != null) {
                                                    R.string.edit_m3u_playlist
                                                } else {
                                                    R.string.add_m3u_url
                                                },
                                        ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (isLandscape) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        AppTextField(
                                            modifier = Modifier.weight(0.32f).focusRequester(m3uNameRequester),
                                            value = m3uName,
                                            onValueChange = { m3uName = it },
                                            label = stringResource(id = R.string.display_name),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { m3uUrlRequester.requestFocus() }),
                                        )
                                        AppTextField(
                                            modifier = Modifier.weight(0.38f).focusRequester(m3uUrlRequester),
                                            value = m3uUrl,
                                            onValueChange = { m3uUrl = it },
                                            label = stringResource(id = R.string.m3u_url),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { m3uEpgRequester.requestFocus() }),
                                        )
                                        AppTextField(
                                            modifier = Modifier.weight(0.30f).focusRequester(m3uEpgRequester),
                                            value = m3uEpgUrl,
                                            onValueChange = { m3uEpgUrl = it },
                                            label = stringResource(id = R.string.epg_url_optional),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = {}),
                                        )
                                    }
                                } else {
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(m3uNameRequester),
                                        value = m3uName,
                                        onValueChange = { m3uName = it },
                                        label = stringResource(id = R.string.display_name),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { m3uUrlRequester.requestFocus() }),
                                    )
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(m3uUrlRequester),
                                        value = m3uUrl,
                                        onValueChange = { m3uUrl = it },
                                        label = stringResource(id = R.string.m3u_url),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { m3uEpgRequester.requestFocus() }),
                                    )
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(m3uEpgRequester),
                                        value = m3uEpgUrl,
                                        onValueChange = { m3uEpgUrl = it },
                                        label = stringResource(id = R.string.epg_url_optional),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = {}),
                                    )
                                }

                                if (m3uHasError) {
                                    Text(
                                        stringResource(id = R.string.invalid_m3u_url),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (m3uValidating) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            stringResource(id = R.string.validating_m3u_url),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                    AppSecondaryButton(
                                        text = stringResource(id = R.string.cancel),
                                        enabled = !m3uValidating,
                                        onClick = { resetForms() },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    AppPrimaryButton(
                                        text = stringResource(id = R.string.save),
                                        enabled = !m3uValidating,
                                        onClick = {
                                            if (m3uUrl.isNotBlank() && !m3uValidating) {
                                                m3uValidating = true
                                                m3uHasError = false
                                                scope.launch {
                                                    val ok = onValidateM3U(m3uUrl)
                                                    m3uValidating = false
                                                    if (ok) {
                                                        val editId = editingPlaylistId
                                                        if (editId != null) {
                                                            onUpdateM3U(
                                                                editId,
                                                                m3uName.ifBlank { defaultM3uName },
                                                                m3uUrl,
                                                                m3uEpgUrl,
                                                            )
                                                        } else {
                                                            onAddM3U(
                                                                m3uName.ifBlank { defaultM3uName },
                                                                m3uUrl,
                                                                m3uEpgUrl,
                                                            )
                                                        }
                                                        resetForms()
                                                    } else {
                                                        m3uHasError = true
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }
                            }

                            PlaylistFormType.XTREAM -> {
                                Text(
                                    text =
                                        stringResource(
                                            id =
                                                if (editingPlaylistId != null) {
                                                    R.string.edit_xtream_playlist
                                                } else {
                                                    R.string.add_xtream_code
                                                },
                                        ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (isLandscape) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        AppTextField(
                                            modifier = Modifier.weight(1f).focusRequester(xNameRequester),
                                            value = xtreamName,
                                            onValueChange = { xtreamName = it },
                                            label = stringResource(id = R.string.display_name),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { xHostRequester.requestFocus() }),
                                        )
                                        AppTextField(
                                            modifier = Modifier.weight(1f).focusRequester(xHostRequester),
                                            value = xtreamHost,
                                            onValueChange = { xtreamHost = it },
                                            label = stringResource(id = R.string.host_url),
                                            placeholder = stringResource(id = R.string.example_host),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { xUserRequester.requestFocus() }),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        AppTextField(
                                            modifier = Modifier.weight(1f).focusRequester(xUserRequester),
                                            value = xtreamUsername,
                                            onValueChange = { xtreamUsername = it },
                                            label = stringResource(id = R.string.username),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { xPassRequester.requestFocus() }),
                                        )
                                        AppTextField(
                                            modifier = Modifier.weight(1f).focusRequester(xPassRequester),
                                            value = xtreamPassword,
                                            onValueChange = { xtreamPassword = it },
                                            label = stringResource(id = R.string.password),
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions =
                                                KeyboardOptions(
                                                    keyboardType = KeyboardType.Password,
                                                    imeAction = ImeAction.Done,
                                                ),
                                            keyboardActions = KeyboardActions(onDone = {}),
                                        )
                                    }
                                } else {
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(xNameRequester),
                                        value = xtreamName,
                                        onValueChange = { xtreamName = it },
                                        label = stringResource(id = R.string.display_name),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { xHostRequester.requestFocus() }),
                                    )
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(xHostRequester),
                                        value = xtreamHost,
                                        onValueChange = { xtreamHost = it },
                                        label = stringResource(id = R.string.host_url),
                                        placeholder = stringResource(id = R.string.example_host),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { xUserRequester.requestFocus() }),
                                    )
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(xUserRequester),
                                        value = xtreamUsername,
                                        onValueChange = { xtreamUsername = it },
                                        label = stringResource(id = R.string.username),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { xPassRequester.requestFocus() }),
                                    )
                                    AppTextField(
                                        modifier = Modifier.fillMaxWidth().focusRequester(xPassRequester),
                                        value = xtreamPassword,
                                        onValueChange = { xtreamPassword = it },
                                        label = stringResource(id = R.string.password),
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions =
                                            KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done,
                                            ),
                                        keyboardActions = KeyboardActions(onDone = {}),
                                    )
                                }

                                if (xtreamHasError) {
                                    Text(
                                        stringResource(id = R.string.invalid_xtream),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (xtreamValidating) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            stringResource(id = R.string.testing_connection),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                    AppSecondaryButton(
                                        text = stringResource(id = R.string.cancel),
                                        enabled = !xtreamValidating,
                                        onClick = { resetForms() },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    AppPrimaryButton(
                                        text = stringResource(id = R.string.save),
                                        enabled = !xtreamValidating,
                                        onClick = {
                                            val inputsValid =
                                                xtreamHost.isNotBlank() &&
                                                    xtreamUsername.isNotBlank() &&
                                                    xtreamPassword.isNotBlank() &&
                                                    !xtreamValidating
                                            if (inputsValid) {
                                                xtreamValidating = true
                                                xtreamHasError = false
                                                scope.launch {
                                                    val ok =
                                                        onValidateXtream(
                                                            xtreamHost,
                                                            xtreamUsername,
                                                            xtreamPassword,
                                                        )
                                                    xtreamValidating = false
                                                    if (ok) {
                                                        val editId = editingPlaylistId
                                                        if (editId != null) {
                                                            onUpdateXtream(
                                                                editId,
                                                                xtreamName.ifBlank { defaultXtreamName },
                                                                xtreamHost,
                                                                xtreamUsername,
                                                                xtreamPassword,
                                                            )
                                                        } else {
                                                            onAddXtream(
                                                                xtreamName.ifBlank { defaultXtreamName },
                                                                xtreamHost,
                                                                xtreamUsername,
                                                                xtreamPassword,
                                                            )
                                                        }
                                                        resetForms()
                                                    } else {
                                                        xtreamHasError = true
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }
                            }

                            null -> Unit
                        }
                    }
                }
            }
        }

        @Composable
        fun ActionTilesRow() {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_from_phone),
                        badge = "QR",
                        gradient = QrCardGradient,
                        isLandscape = true,
                        selected = activeForm == PlaylistFormType.QR,
                        onClick = {
                            activeForm =
                                if (activeForm == PlaylistFormType.QR) null else PlaylistFormType.QR
                        },
                        modifier = Modifier.weight(1f).height(tileHeightLandscape),
                    )
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_xtream_code),
                        badge = "XTREAM",
                        gradient = XtreamCardGradient,
                        isLandscape = true,
                        selected = activeForm == PlaylistFormType.XTREAM,
                        onClick = {
                            activeForm =
                                if (activeForm == PlaylistFormType.XTREAM) null else PlaylistFormType.XTREAM
                        },
                        modifier = Modifier.weight(1f).height(tileHeightLandscape),
                    )
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_m3u_url),
                        badge = "M3U",
                        gradient = M3uCardGradient,
                        isLandscape = true,
                        selected = activeForm == PlaylistFormType.M3U,
                        onClick = {
                            activeForm =
                                if (activeForm == PlaylistFormType.M3U) null else PlaylistFormType.M3U
                        },
                        modifier = Modifier.weight(1f).height(tileHeightLandscape),
                    )
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_sample_playlist),
                        badge = "DEMO",
                        gradient = SampleCardGradient,
                        isLandscape = true,
                        selected = false,
                        onClick = {
                            resetForms()
                            onAddSamplePlaylist()
                        },
                        modifier = Modifier.weight(1f).height(tileHeightLandscape),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_from_phone),
                        badge = "QR",
                        gradient = QrCardGradient,
                        isLandscape = false,
                        selected = activeForm == PlaylistFormType.QR,
                        onClick = {
                            activeForm =
                                if (activeForm == PlaylistFormType.QR) null else PlaylistFormType.QR
                        },
                        modifier = Modifier.fillMaxWidth().height(tileHeightPortrait),
                    )
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_xtream_code),
                        badge = "XTREAM",
                        gradient = XtreamCardGradient,
                        isLandscape = false,
                        selected = activeForm == PlaylistFormType.XTREAM,
                        onClick = {
                            activeForm =
                                if (activeForm == PlaylistFormType.XTREAM) null else PlaylistFormType.XTREAM
                        },
                        modifier = Modifier.fillMaxWidth().height(tileHeightPortrait),
                    )
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_m3u_url),
                        badge = "M3U",
                        gradient = M3uCardGradient,
                        isLandscape = false,
                        selected = activeForm == PlaylistFormType.M3U,
                        onClick = {
                            activeForm =
                                if (activeForm == PlaylistFormType.M3U) null else PlaylistFormType.M3U
                        },
                        modifier = Modifier.fillMaxWidth().height(tileHeightPortrait),
                    )
                    PlaylistActionTile(
                        title = stringResource(id = R.string.add_sample_playlist),
                        badge = "DEMO",
                        gradient = SampleCardGradient,
                        isLandscape = false,
                        selected = false,
                        onClick = {
                            resetForms()
                            onAddSamplePlaylist()
                        },
                        modifier = Modifier.fillMaxWidth().height(tileHeightPortrait),
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (playlists.isEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                    contentAlignment = if (activeForm == null) Alignment.Center else Alignment.TopCenter,
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .widthIn(max = if (isLandscape) 920.dp else 460.dp)
                                .animateContentSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AnimatedVisibility(visible = activeForm == null) {
                            Text(
                                text = stringResource(id = R.string.no_playlists_saved),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 16.dp),
                            )
                        }

                        ActionTilesRow()
                        InlinePlaylistForm()
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().animateContentSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "inline_add_panel") {
                        AnimatedVisibility(
                            visible = showAddPanel && editingPlaylistId == null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            ) {
                                ActionTilesRow()
                                InlinePlaylistForm()
                            }
                        }
                    }

                    items(playlists, key = { it.id }) { playlist ->
                        val isActive = playlist.id == activePlaylistId
                        val isLoadingThis = playlist.id == loadingPlaylistId
                        val isEditingThis = playlist.id == editingPlaylistId
                        val cardShape = RoundedCornerShape(16.dp)

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = cardShape,
                                color =
                                    if (isActive) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    },
                                border =
                                    BorderStroke(
                                        width = if (isActive || isEditingThis) 1.5.dp else 1.dp,
                                        color =
                                            if (isActive || isEditingThis) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = playlist.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            ) {
                                                Text(
                                                    text = playlist.type.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                            PlaylistExpirationLabel(
                                                expiresAt = playlist.expiresAt,
                                            )
                                        }
                                    }

                                    when {
                                        isLoadingThis -> {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        }
                                        isActive -> {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                            ) {
                                                Text(
                                                    text = stringResource(id = R.string.active),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                        else -> {
                                            AppPrimaryButton(
                                                text = stringResource(id = R.string.set_active),
                                                onClick = { onSelectPlaylist(playlist.id) },
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { startEditing(playlist) },
                                        modifier = Modifier.size(38.dp).tvFocusBorder(shape = CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = stringResource(id = R.string.edit),
                                            tint =
                                                if (isEditingThis) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                                },
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (isEditingThis) resetForms()
                                            onDeletePlaylist(playlist.id)
                                        },
                                        modifier = Modifier.size(38.dp).tvFocusBorder(shape = CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(id = R.string.delete),
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        )
                                    }
                                }
                            }

                            if (isEditingThis) {
                                InlinePlaylistForm()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistActionTile(
    title: String,
    badge: String,
    gradient: List<Color>,
    isLandscape: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        modifier =
            modifier
                .onFocusChanged { isFocused = it.isFocused }
                .clip(shape)
                .clickable(onClick = onClick),
        shape = shape,
        color = Color.Transparent,
        border =
            BorderStroke(
                width =
                    when {
                        isFocused -> 3.dp
                        selected -> 2.dp
                        else -> 1.dp
                    },
                color =
                    when {
                        isFocused -> Color.White
                        selected -> Color.White.copy(alpha = 0.85f)
                        else -> Color.White.copy(alpha = 0.22f)
                    },
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(colors = gradient))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (isLandscape) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}
