package com.hazel.android.ui.screens.download

import com.hazel.android.ui.components.DialogSystemBars
import com.hazel.android.ui.components.backButtonShape
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.pluralStringResource
import com.hazel.android.ui.screens.history.CookieAction
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.hazel.android.HazelApp
import com.hazel.android.R
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.data.SaveDirs
import com.hazel.android.data.SearchHistoryKind
import com.hazel.android.data.SearchHistoryRepository
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.extractor.SearchSource
import com.hazel.android.download.extractor.SearchSuggestions
import com.hazel.android.gallery.GalleryRequest
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.PickChip
import com.hazel.android.ui.components.pressCorner
import com.hazel.android.ui.components.pressScale
import com.hazel.android.ui.screens.gallery.GallerySiteRow
import com.hazel.android.ui.screens.preferences.groupShape
import com.hazel.android.ui.theme.accentInk
import com.hazel.android.ui.theme.accentTint
import com.hazel.android.ui.theme.glassScreen
import com.hazel.android.util.LinkKey
import com.hazel.android.util.MediaOpener
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Full screen search and link entry.
 *
 * Links are read as links; anything else is searched for on the site picked in the chips
 * under the field. More than one link can be queued before anything is read: the plus
 * button parks a typed link in a list under the field and clears the field for the next one.
 *
 * Earlier searches and links sit underneath, with suggestions from Google when those are
 * turned on. Tapping one uses it; the arrow beside it puts it in the field for editing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    initialQuery: String = "",
    onSearch: (List<String>) -> Unit,
    onSearchWords: (String, SearchSource) -> Unit,
    onClearResults: () -> Unit = {},
    imagesFirst: Boolean = false,
    onSearchImages: (GalleryRequest) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboard.current
    val focusRequester = remember { FocusRequester() }

    val mediaHistory by remember(context) { SearchHistoryRepository.getHistory(context, SearchHistoryKind.MEDIA) }
        .collectAsState(initial = emptyList())
    val galleryHistory by remember(context) { SearchHistoryRepository.getHistory(context, SearchHistoryKind.GALLERY) }
        .collectAsState(initial = emptyList())

    var text by remember { mutableStateOf(initialQuery) }
    // Opens on the last search, all selected so typing replaces it; the field keeps the
    // keyboard's own state, and text set from outside puts the cursor at its end.
    var fieldValue by remember { mutableStateOf(TextFieldValue(initialQuery, TextRange(0, initialQuery.length))) }
    val shownValue = if (fieldValue.text == text) fieldValue else TextFieldValue(text, TextRange(text.length))
    val untouched = initialQuery.isNotEmpty() && text == initialQuery
    var queued by remember { mutableStateOf(listOf<String>()) }

    // Everything already downloaded, so a repeat can be raised before the link is read.
    val downloaded by remember(context) { DownloadHistoryRepository.getHistory(context) }
        .collectAsState(initial = emptyList())

    // The links waiting on an answer, paired with the copy already on the device.
    var pendingDuplicate by remember {
        mutableStateOf<Pair<List<String>, HistoryEntry>?>(null)
    }

    var menuOpen by remember { mutableStateOf(false) }
    val statusToast = rememberStatusToastState()
    // The remembered link a long press asked to remove, until the dialog is answered.
    var removing by remember { mutableStateOf<String?>(null) }
    // The same for a link in the list waiting to be read.
    var removingQueued by remember { mutableStateOf<String?>(null) }

    // Needed only to open the folder a repeat warning refers to.
    val saveDirs by remember(context) { SettingsRepository.getSaveDirs(context) }.collectAsState(initial = SaveDirs())

    val source by remember(context) { SettingsRepository.getSearchSource(context) }.collectAsState(initial = SearchSource.DEFAULT)
    val suggestionsOn by remember(context) { SettingsRepository.getSearchSuggestions(context) }.collectAsState(initial = false)
    // Opens on the side of the tab it came from: Home searches media, the Gallery tab images.
    var images by remember { mutableStateOf(imagesFirst) }
    val historyKind = if (images) SearchHistoryKind.GALLERY else SearchHistoryKind.MEDIA
    val history = if (images) galleryHistory else mediaHistory
    // Picked Recent rows; picking ends once none are left. Each tab picks and filters alone.
    var selected by remember(images) { mutableStateOf(emptySet<String>()) }
    val selecting = selected.isNotEmpty()
    var removingSelected by remember { mutableStateOf(false) }
    // The site Recent is narrowed to: null for all of it, WORDS_FILTER for plain words.
    var siteFilter by remember(images) { mutableStateOf<String?>(null) }
    var siteDialogOpen by remember { mutableStateOf(false) }
    val sites = remember(history) { history.associateWith { SearchHistoryRepository.siteOf(it) ?: WORDS_FILTER } }
    val siteCounts = remember(sites) {
        sites.values.groupingBy { it }.eachCount().toList()
            .sortedWith(compareBy<Pair<String, Int>> { it.first == WORDS_FILTER }.thenByDescending { it.second })
    }
    // A site whose last entry has gone stops narrowing the list.
    val activeSite = siteFilter?.takeIf { key -> siteCounts.any { it.first == key } }
    LaunchedEffect(activeSite) { if (activeSite == null) siteFilter = null }
    val gallerySite by remember(context) { SettingsRepository.getGallerySearchSitePicked(context) }
        .collectAsState(initial = null)
    var guideOpen by remember { mutableStateOf(false) }
    if (guideOpen) SearchGuideScreen(onBack = { guideOpen = false })

    // Links already queued are hidden from the list, and what is being typed filters it.
    // The last search, still as it opened, leaves every past search in view.
    val filterBy = if (untouched) "" else text.trim()
    val suggestions = remember(history, filterBy, queued, activeSite) {
        history.filter {
            it !in queued && it.contains(filterBy, ignoreCase = true) && (activeSite == null || sites[it] == activeSite)
        }
    }
    // Picks follow what Recent shows, so every action works on rows in view.
    LaunchedEffect(suggestions) {
        if (selected.isNotEmpty()) selected = selected intersect suggestions.toSet()
    }
    fun toggle(entry: String) {
        selected = if (entry in selected) selected - entry else selected + entry
    }

    val typingWords = text.isNotBlank() && !untouched && !isLinks(text)

    // Google's completions for words being typed, asked for once typing pauses.
    var remote by remember { mutableStateOf(listOf<String>()) }
    LaunchedEffect(text, source, suggestionsOn) {
        if (!suggestionsOn || !typingWords) {
            remote = emptyList()
            return@LaunchedEffect
        }
        delay(SUGGESTION_DELAY_MS)
        remote = SearchSuggestions.forQuery(text, source)
    }
    val remoteShown = remember(remote, suggestions) {
        remote.filter { hint -> suggestions.none { it.equals(hint, ignoreCase = true) } }
    }

    /**
     * Splits what is in the field into the links it holds.
     *
     * Someone with several links to hand copies them together and pastes them together,
     * separated by whatever the place they came from used: a space, a newline, a tab. The
     * field used to take the whole paste as one link, which cannot match an address and was
     * reported as the paste being invalid rather than as several links having arrived.
     */
    fun typedLinks(): List<String> =
        text.split(WHITESPACE).map { it.trim() }.filter { it.isNotBlank() }

    // A link already in the list, even spelled differently, is not added twice. When that is
    // all the field holds it stays put and says so, rather than vanishing as if added.
    fun queueCurrent() {
        // Words are never queued as links, prefilled or typed.
        if (!isLinks(text)) return
        val typed = typedLinks()
        val entries = typed.filterNot { link -> queued.any { it == link || LinkKey.sameMedia(it, link) } }
            .distinctBy { LinkKey.canonical(it).ifBlank { it } }
        if (entries.isEmpty() && typed.isNotEmpty()) {
            Toast.makeText(context, resources.getString(R.string.search_link_already_added), Toast.LENGTH_SHORT).show()
            return
        }
        queued = queued + entries
        text = ""
    }

    fun startSearch(links: List<String>) {
        keyboard?.hide()
        HazelApp.instance.applicationScope.launch(Dispatchers.IO) {
            val app = context.applicationContext
            if (!SettingsRepository.getIncognito(app).first()) {
                links.forEach { SearchHistoryRepository.record(app, it, SearchHistoryKind.MEDIA) }
            }
        }
        onSearch(links)
    }

    fun searchWords(words: String) {
        keyboard?.hide()
        onSearchWords(words.trim(), source)
    }

    fun submitImages() {
        if (queued.isEmpty() && text.isNotBlank() && !isLinks(text)) {
            val site = gallerySite
            if (site == null) {
                Toast.makeText(context, context.getString(R.string.gallery_search_pick_site), Toast.LENGTH_SHORT).show()
            } else {
                keyboard?.hide()
                onSearchImages(GalleryRequest.Search(text.trim(), site))
            }
            return
        }
        val links = (queued + typedLinks()).filter { it.isNotBlank() }.distinct()
        if (links.isEmpty()) return
        keyboard?.hide()
        onSearchImages(GalleryRequest.Links(links))
    }

    fun submit() {
        if (images) {
            submitImages()
            return
        }
        if (queued.isEmpty() && text.isNotBlank() && !isLinks(text)) {
            searchWords(text)
            return
        }
        // Words left in the field beside queued links are not read as links.
        val typed = if (isLinks(text)) typedLinks() else emptyList()
        val all = (queued + typed).filter { it.isNotBlank() }.distinct()
        if (all.isEmpty()) return

        scope.launch {
            // Raised here rather than after the link has been read, because this is where
            // the choice still costs nothing: going back means editing the field that is
            // already open, and leaving it means the seconds of reading are never spent.
            //
            // Matched on what the link points at rather than on how it is spelled, so a
            // share link and an address-bar link for the same video count as one. Only a
            // copy still on the device counts: an entry whose file has since been deleted
            // is no reason to stop anyone downloading it again.
            val existing = all.firstNotNullOfOrNull { link ->
                downloaded
                    .firstOrNull { LinkKey.sameMedia(it.url, link) }
                    ?.takeIf { DownloadHistoryRepository.fileExists(context, it) }
            }

            if (existing != null) pendingDuplicate = all to existing else startSearch(all)
        }
    }

    /**
     * Takes whatever is on the clipboard and reads it straight away.
     *
     * A link almost always arrives by being copied somewhere else, so the field's first act
     * is nearly always a paste followed by a confirm. This is those two steps as one. It
     * goes through [submit], so a paste of several links is split the same way a typed one
     * is and a link already downloaded still raises the same warning.
     */
    fun pasteAndSearch() = scope.launch {
        val pasted = clipboard.getClipEntry()?.clipData
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()
            .orEmpty().trim()
        if (pasted.isBlank()) {
            Toast.makeText(
                context,
                resources.getString(R.string.search_nothing_to_paste),
                Toast.LENGTH_SHORT
            ).show()
            return@launch
        }
        text = pasted
        submit()
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // Shown as a dialog rather than as screen content so it covers the app bar and the
    // navigation bar too. Link entry takes over the whole screen while it is open.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            // The dialog is told to lay itself out against the real window rather than
            // inside what the system leaves over. Without it the keyboard's height is
            // reported as nothing, which is fine for a screen that only stacks downwards
            // and wrong for the paste control, which hangs off the bottom corner and was
            // being drawn underneath the keyboard. The bars are paid for below instead.
            decorFitsSystemWindows = false
        )
    ) {
        DialogSystemBars()
        BackHandler(enabled = true) { onDismiss() }
        BackHandler(enabled = selecting) { selected = emptySet() }

        pendingDuplicate?.let { (links, existing) ->
            AlreadyDownloadedDialog(
                entry = existing,
                onPlay = { com.hazel.android.ui.components.player.OfflinePlayback.play(context, existing) },
                onOpenLocation = {
                    MediaOpener.openLocation(context, saveDirs.of(existing.isVideo).uri, existing.isVideo)
                },
                onDownloadAgain = {
                    pendingDuplicate = null
                    startSearch(links)
                },
                onDismiss = { pendingDuplicate = null }
            )
        }

        removing?.let { entry ->
            val kind = historyKind
            RemoveEntryDialog(
                entry = entry,
                onConfirm = {
                    removing = null
                    HazelApp.instance.applicationScope.launch(Dispatchers.IO) {
                        SearchHistoryRepository.remove(context.applicationContext, entry, kind)
                    }
                },
                onDismiss = { removing = null },
                onSelect = {
                    removing = null
                    selected = selected + entry
                }
            )
        }

        if (removingSelected) {
            val kind = historyKind
            val gone = selected
            RemoveEntriesDialog(
                count = gone.size,
                onConfirm = {
                    removingSelected = false
                    selected = emptySet()
                    HazelApp.instance.applicationScope.launch(Dispatchers.IO) {
                        SearchHistoryRepository.removeAll(context.applicationContext, gone, kind)
                    }
                },
                onDismiss = { removingSelected = false }
            )
        }

        if (siteDialogOpen) {
            SiteFilterDialog(
                counts = siteCounts,
                total = history.size,
                current = activeSite,
                onPick = { siteFilter = it },
                onDismiss = { siteDialogOpen = false }
            )
        }

        removingQueued?.let { entry ->
            RemoveEntryDialog(
                entry = entry,
                body = stringResource(R.string.search_remove_from_list_body),
                onConfirm = {
                    removingQueued = null
                    queued = queued - entry
                },
                onDismiss = { removingQueued = null }
            )
        }

        val optionsPrefs = rememberSearchOptionsPrefs()
        if (menuOpen) {
            SearchOptionsSheet(
                onClearResults = {
                    if (untouched) text = ""
                    onClearResults()
                },
                onDismiss = { menuOpen = false },
                imagesFirst = images,
                onCleared = statusToast::show,
                prefs = optionsPrefs
            )
        }

        Surface(
            modifier = Modifier.fillMaxSize().glassScreen(),
            color = MaterialTheme.colorScheme.background
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // What the window no longer does for itself. The screen keeps clear of the
                // status bar at the top and the navigation bar at the foot exactly as it
                // did, and the keyboard is now something the layout can see.
                .systemBarsPadding()
        ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // ── Title row: back, the screen's name, and the search options ──
            // While rows are picked, the actions on them take its place.
            if (selecting) {
                SearchSelectionBar(
                    count = selected.size,
                    allChosen = selected.size == suggestions.size,
                    onClose = { selected = emptySet() },
                    onToggleAll = {
                        selected = if (selected.size == suggestions.size) emptySet() else suggestions.toSet()
                    },
                    onCopy = {
                        copyEntries(context, resources, suggestions.filter { it in selected })
                        selected = emptySet()
                    },
                    onRemove = { removingSelected = true },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = 44.dp)
                )
            } else Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(start = 4.dp),
                    shape = backButtonShape()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBackIos,
                        contentDescription = stringResource(R.string.search_back),
                        // The glyph sits left in its box; nudged so it reads centred.
                        modifier = Modifier.size(20.dp).padding(start = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    stringResource(R.string.fetch_settings_search),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                SearchHeaderGroup(
                    showSearch = queued.isNotEmpty(),
                    onSearch = { submit() },
                    filterActive = activeSite != null,
                    canFilter = history.isNotEmpty(),
                    onFilter = { siteDialogOpen = true },
                    onGuide = { guideOpen = true },
                    onMenu = { menuOpen = true },
                    modifier = Modifier.padding(end = 8.dp)
                )
            }

            // ── The field, with clear inside it and add just after it ──
            // A long link gets nearly the whole row, and the actions on what is typed sit
            // beside it rather than crowding the title row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            Surface(
                // The home bar's height and cookie, so opening search does not change its size.
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.fillMaxHeight().padding(start = 8.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // The same accent cookie the home bar leads with; here it also runs the search.
                    val cookiePress = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .pressScale(cookiePress, pressed = 0.9f)
                            .size(38.dp)
                            .clip(MaterialShapes.Cookie7Sided.toShape())
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(
                                interactionSource = cookiePress,
                                indication = ripple(),
                                role = Role.Button,
                                onClick = { submit() }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_search),
                            contentDescription = stringResource(R.string.fetch_settings_search),
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = shownValue,
                        onValueChange = {
                            fieldValue = it
                            text = it.text
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        decorationBox = { field ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (text.isEmpty()) Text(
                                    stringResource(R.string.search_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                field()
                            }
                        }
                    )

                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides FIELD_ACTION_SIZE) {
                        if (text.isNotBlank() || queued.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    text = ""
                                    queued = emptyList()
                                },
                                modifier = Modifier.size(FIELD_ACTION_SIZE)
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.search_clear),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
            // Parks the typed link so another can be entered.
            if (isLinks(text)) {
                Spacer(modifier = Modifier.width(8.dp))
                val addPress = remember { MutableInteractionSource() }
                Surface(
                    onClick = { queueCurrent() },
                    shape = RoundedCornerShape(16.dp),
                    color = com.hazel.android.ui.theme.accentTint(),
                    contentColor = com.hazel.android.ui.theme.accentInk(),
                    interactionSource = addPress,
                    modifier = Modifier.pressScale(addPress, pressed = 0.92f).size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.search_add_link))
                    }
                }
            }
            }

            // ── Media or Gallery, then where to search ──
            // Sources and sites only apply to words, so with a link they step back.
            MediaGallerySwitch(
                gallery = images,
                onGallery = { images = it },
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp)
            )
            val forLinks = queued.isNotEmpty() || isLinks(text)
            val chipsAlpha by androidx.compose.animation.core.animateFloatAsState(if (forLinks) 0.38f else 1f, label = "chipsDim")
            if (images) {
                GallerySiteRow(
                    selected = gallerySite,
                    onSelect = { site -> scope.launch { SettingsRepository.setGallerySearchSitePicked(context, site) } },
                    modifier = Modifier.padding(bottom = 10.dp).graphicsLayer { alpha = chipsAlpha }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = chipsAlpha }
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchSource.entries.forEach { option ->
                        PickChip(
                            label = stringResource(option.labelRes),
                            selected = option == source,
                            onClick = { scope.launch { SettingsRepository.setSearchSource(context, option) } }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // ── Queued links ──
            // How many, and the one action that reads them all, over the links themselves as
            // one group of rows. Holding a row asks before taking it out; a tap does nothing,
            // so a link is never lost to a stray touch.
            if (queued.isNotEmpty()) {
                Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = QUEUE_MAX_HEIGHT)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        queued.forEachIndexed { index, entry ->
                            QueuedLinkRow(
                                entry = entry,
                                position = index + 1,
                                shape = groupShape(index, queued.size),
                                onHold = { removingQueued = entry }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }

            // ── History and suggestions ──
            if (suggestions.isEmpty() && remoteShown.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        if (history.isEmpty()) stringResource(R.string.search_empty_history)
                        else stringResource(R.string.search_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (suggestions.isNotEmpty()) item(key = "recent") {
                        Text(
                            stringResource(R.string.search_recent).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 22.dp, top = 14.dp, bottom = 8.dp)
                        )
                    }
                    itemsIndexed(suggestions, key = { _, it -> it }) { index, entry ->
                        SwipeActionsRow(
                            shape = groupShape(index, suggestions.size),
                            removeAsked = removing == entry,
                            onSwipeToStart = { selected = selected + entry },
                            onSwipeToEnd = { removing = entry },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp)
                        ) { swiping ->
                            HistoryRow(
                                query = entry,
                                picked = if (selecting) entry in selected else null,
                                solid = swiping,
                                onUse = {
                                    if (selecting) toggle(entry)
                                    else {
                                        text = entry
                                        submit()
                                    }
                                },
                                onFill = { text = entry },
                                onHold = { if (selecting) toggle(entry) else removing = entry }
                            )
                        }
                    }
                    items(remoteShown, key = { "suggestion:$it" }) { hint ->
                        SuggestionRow(
                            query = hint,
                            onUse = { searchWords(hint) },
                            onFill = { text = hint }
                        )
                    }
                    }
                }
            }

            // ── Paste ──
            //
            // A link is nearly always copied somewhere else first, so the opening move on
            // this screen is a paste and then a confirm. This is the two of them at once.
            // It goes through the same submit the field does, so a paste holding several
            // links is split the way a typed one is and a link already downloaded still
            // raises the same warning.
            //
            // Offered only with nothing entered, which is the moment it stands for, and
            // held clear of the keyboard that is up for as long as this screen is.
            if ((text.isBlank() || untouched) && queued.isEmpty() && !selecting) {
                PasteButton(
                    stamp = rememberClipStamp(),
                    onClick = { pasteAndSearch() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .imePadding()
                        .padding(20.dp),
                    description = stringResource(R.string.search_paste_and_fetch)
                )
            }
            StatusToastHost(
                statusToast,
                Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 88.dp)
            )
        }
        }
    }
}

/**
 * One link waiting to be read: its place in the list, then the site it is on, with the rest
 * of the address dimmed under it so the two are easy to tell apart at a glance.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueuedLinkRow(
    entry: String,
    position: Int,
    shape: RoundedCornerShape,
    onHold: () -> Unit
) {
    val (site, rest) = remember(entry) { linkParts(entry) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .combinedClickable(
                onClick = {},
                onLongClick = onHold,
                onLongClickLabel = stringResource(R.string.search_remove)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                position.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                site,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (rest.isNotEmpty()) {
                Text(
                    rest,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * A link as the site it is on and the rest of its address: `youtu.be` and `/abc?si=x`.
 * The leading `www.` is dropped from the site. Anything that does not read as an address
 * comes back whole, as the site, with nothing after it.
 */
internal fun linkParts(link: String): Pair<String, String> {
    val withScheme = if ("://" in link) link else "https://$link"
    val uri = runCatching { URI(withScheme) }.getOrNull()
    val host = uri?.host?.removePrefix("www.")
    if (uri == null || host.isNullOrBlank()) return link to ""
    val rest = (uri.rawPath ?: "") + (uri.rawQuery?.let { "?$it" } ?: "")
    return host to rest
}

/**
 * What can be done with a link, raised by holding its row: copy or share it, start picking
 * several ([onSelect], when given), or remove it from the search history by default, or from
 * wherever [body] says. The entry heads the dialog, so it is plain which one is meant.
 */
@Composable
internal fun RemoveEntryDialog(
    entry: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: String = stringResource(R.string.search_remove_confirm_body),
    onSelect: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Link, contentDescription = null) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        entry,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                Text(body, style = MaterialTheme.typography.bodyMedium)
                // Same cookie tiles as a download's sheet; Remove waits in the group below.
                val neutral = MaterialTheme.colorScheme.surfaceContainerHighest
                val ink = MaterialTheme.colorScheme.onSurface
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val tile = Modifier.weight(1f)
                    if (onSelect != null) {
                        CookieAction(Icons.Filled.Checklist, R.string.history_menu_select, true, neutral, ink, modifier = tile, onClick = onSelect)
                    }
                    CookieAction(ImageVector.vectorResource(R.drawable.ic_copy), R.string.sheet_link_copy, true, neutral, ink, modifier = tile) {
                        copyEntries(context, resources, listOf(entry))
                        onDismiss()
                    }
                    CookieAction(ImageVector.vectorResource(R.drawable.ic_share), R.string.properties_share, true, neutral, ink, modifier = tile) {
                        shareEntries(context, listOf(entry))
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            ConnectedDialogButtons(
                listOf(
                    DialogAction(stringResource(R.string.search_remove), removeButtonColors(), onConfirm),
                    DialogAction(stringResource(R.string.search_dismiss), tonalButtonColors(), onDismiss)
                )
            )
        }
    )
}

/** Asks once before the picked entries leave the search history together. */
@Composable
internal fun RemoveEntriesDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
        text = {
            Text(
                pluralStringResource(R.plurals.search_remove_selected, count, count),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            ConnectedDialogButtons(
                listOf(
                    DialogAction(stringResource(R.string.search_remove), removeButtonColors(), onConfirm),
                    DialogAction(stringResource(R.string.search_dismiss), tonalButtonColors(), onDismiss)
                )
            )
        }
    )
}

@Composable
private fun removeButtonColors() = androidx.compose.material3.ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer
)

@Composable
private fun tonalButtonColors() = androidx.compose.material3.ButtonDefaults.buttonColors(
    containerColor = accentTint(),
    contentColor = accentInk()
)

/** Puts [entries] on the clipboard, one per line. */
internal fun copyEntries(context: android.content.Context, resources: android.content.res.Resources, entries: List<String>) {
    copySheetLink(context, entries.joinToString("\n"))
    // Android 13 and later show their own notice of a copy.
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, resources.getString(R.string.search_entry_copied), Toast.LENGTH_SHORT).show()
    }
}

/** Hands [entries] to another app as text, one per line. */
internal fun shareEntries(context: android.content.Context, entries: List<String>) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_TEXT, entries.joinToString("\n"))
    runCatching {
        context.startActivity(
            android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private class DialogAction(val label: String, val colors: androidx.compose.material3.ButtonColors, val onClick: () -> Unit)

private val DialogButtonPadding = 12.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedDialogButtons(actions: List<DialogAction>) {
    val gap = androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween
    val style = MaterialTheme.typography.labelLarge
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val slot = (maxWidth - gap * (actions.size - 1)) / actions.size - DialogButtonPadding * 2
        val sideBySide = with(density) {
            val limit = slot.toPx()
            actions.all { measurer.measure(it.label, style, maxLines = 1).size.width <= limit }
        }
        if (sideBySide) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                actions.forEachIndexed { i, action ->
                    val shapes = when (i) {
                        0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                        actions.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    DialogButton(action, androidx.compose.material3.ButtonShapes(shapes.shape, shapes.pressedShape), Modifier.weight(1f))
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                actions.forEachIndexed { i, action ->
                    val outer = 24.dp
                    val inner = 8.dp
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) outer else inner,
                        topEnd = if (i == 0) outer else inner,
                        bottomStart = if (i == actions.lastIndex) outer else inner,
                        bottomEnd = if (i == actions.lastIndex) outer else inner
                    )
                    DialogButton(action, androidx.compose.material3.ButtonShapes(shape, RoundedCornerShape(inner)), Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DialogButton(action: DialogAction, shapes: androidx.compose.material3.ButtonShapes, modifier: Modifier) {
    androidx.compose.material3.Button(
        onClick = action.onClick,
        shapes = shapes,
        colors = action.colors,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = DialogButtonPadding),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Text(action.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One remembered link. The row searches it, holding it offers what can be done with it, and
 * the arrow puts it in the field for editing. While rows are being picked ([picked] not
 * null) a tap or hold picks it instead, and a tick takes the arrow's place.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    query: String,
    picked: Boolean?,
    solid: Boolean,
    onUse: () -> Unit,
    onFill: () -> Unit,
    onHold: () -> Unit
) {
    // Its shape comes from the swipe wrapper around it. Pressed, it squeezes slightly and
    // lights up, the way the app's other controls answer.
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressed = 0.97f)
            // Solid while dragged, so the swipe's colour only shows in the gap it leaves.
            .background(
                (if (picked == true) accentTint() else MaterialTheme.colorScheme.surfaceContainerLow)
                    .let { if (solid) it.compositeOver(com.hazel.android.ui.theme.opaqueSurface()) else it }
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onUse,
                onLongClick = onHold
            )
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accentTint()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.History,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = accentInk()
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            query,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (picked == null) FillArrow(onFill)
        else Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            com.hazel.android.ui.components.CookieTick(selected = picked, showEmpty = true)
        }
    }
}

/** The arrow at a row's end, pointing up at the field it fills. */
@Composable
private fun FillArrow(onFill: () -> Unit) {
    IconButton(onClick = onFill, modifier = Modifier.size(40.dp)) {
        Icon(
            Icons.AutoMirrored.Filled.CallMade,
            contentDescription = stringResource(R.string.search_edit_before),
            modifier = Modifier
                .size(22.dp)
                .rotate(-90f),
            tint = accentInk()
        )
    }
}

/** A completion offered while typing. The row searches it; the arrow puts it in the field. */
@Composable
private fun SuggestionRow(query: String, onUse: () -> Unit, onFill: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressed = 0.97f)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onUse)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            query,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        FillArrow(onFill)
    }
}

/**
 * Whether [text] is one or more links rather than words to search for: every part of it
 * is an address, with or without its scheme.
 */
internal fun isLinks(text: String): Boolean {
    val parts = text.trim().split(WHITESPACE).filter { it.isNotBlank() }
    return parts.isNotEmpty() && parts.all { part ->
        part.startsWith("http://", ignoreCase = true) ||
            part.startsWith("https://", ignoreCase = true) ||
            part.startsWith("www.", ignoreCase = true) ||
            BARE_ADDRESS.matches(part)
    }
}

/** A host with a dot in it and an optional path, such as youtu.be/abc. */
private val BARE_ADDRESS = Regex("""^[\p{L}\p{N}-]+(\.[\p{L}\p{N}-]+)*\.[\p{L}]{2,}(:\d+)?([/?#]\S*)?$""")

private const val SUGGESTION_DELAY_MS = 250L

/** The clear button inside the field: smaller than the usual 48 dp, so it sits close. */
private val FIELD_ACTION_SIZE = 36.dp

/** How tall the list of queued links grows before it scrolls, so history stays in view. */
private val QUEUE_MAX_HEIGHT = 236.dp

/** Any run of whitespace, which is what separates one pasted link from the next. */
private val WHITESPACE = Regex("""\s+""")

