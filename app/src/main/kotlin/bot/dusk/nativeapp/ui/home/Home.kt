package bot.dusk.nativeapp.ui.home

import bot.dusk.nativeapp.ui.rooms.NewRoomSheet
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.PushPin
import bot.dusk.nativeapp.ui.common.MenuDivider
import bot.dusk.nativeapp.ui.common.MenuHeader
import bot.dusk.nativeapp.ui.common.MenuAction
import bot.dusk.nativeapp.ui.common.GlassDropdown
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import bot.dusk.nativeapp.data.Link
import bot.dusk.nativeapp.protocol.moveBotsToSection
import bot.dusk.nativeapp.ui.LocalSnackbar
import bot.dusk.nativeapp.ui.common.DialogAction
import bot.dusk.nativeapp.ui.common.DialogField
import bot.dusk.nativeapp.ui.common.GlassDialog
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import bot.dusk.nativeapp.ui.common.pressScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bot.dusk.nativeapp.AppModel
import bot.dusk.nativeapp.data.Preset
import bot.dusk.nativeapp.data.WorkspaceState
import bot.dusk.nativeapp.protocol.Bot
import bot.dusk.nativeapp.protocol.HomeLayout
import bot.dusk.nativeapp.protocol.Room
import bot.dusk.nativeapp.ui.LocalModel
import bot.dusk.nativeapp.ui.avatar.BotAvatar
import bot.dusk.nativeapp.ui.avatar.Mood
import bot.dusk.nativeapp.ui.avatar.PixelSprite
import bot.dusk.nativeapp.ui.chat.preview
import bot.dusk.nativeapp.ui.common.ConnectionBanner
import bot.dusk.nativeapp.ui.common.Empty
import bot.dusk.nativeapp.ui.common.GlassIconButton
import bot.dusk.nativeapp.ui.common.Haptic
import bot.dusk.nativeapp.ui.common.LoadingIndicator
import bot.dusk.nativeapp.ui.common.rememberHaptic
import bot.dusk.nativeapp.ui.common.whenText
import bot.dusk.nativeapp.ui.theme.BotColors
import bot.dusk.nativeapp.ui.theme.LocalDusk
import bot.dusk.nativeapp.ui.theme.LocalHaze
import bot.dusk.nativeapp.ui.theme.glass
import bot.dusk.nativeapp.ui.theme.mix
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

fun Bot.mood(state: WorkspaceState): Mood = when {
    waitingOnYou -> Mood.Waiting
    busy || threadId in state.working -> Mood.Working
    else -> Mood.Idle
}

fun Bot.status(state: WorkspaceState): String = when {
    waitingOnYou -> "Needs you"
    busy || threadId in state.working -> task?.title?.takeIf { it.isNotBlank() }?.let { "Working · $it" } ?: "Working…"
    else -> messages?.lastOrNull { !it.hidden && it.kind != "activity" }?.let(::preview) ?: description.ifBlank { "Say hello" }
}

@Composable
fun HomeScreen(
    model: AppModel,
    openBot: (String) -> Unit,
    openRoom: (String) -> Unit,
    openSearch: () -> Unit,
    openSettings: () -> Unit,
    createBot: () -> Unit,
    addPlace: () -> Unit,
    openProfile: (String) -> Unit = {},
) {
    val workspace by model.workspace.collectAsStateWithLifecycle()
    val places by model.places.collectAsStateWithLifecycle()
    val shared by model.shared.collectAsStateWithLifecycle()
    val account by model.account.collectAsStateWithLifecycle()
    val ws = workspace ?: return Empty("No workspace", "Pair this phone with a computer or server.", Modifier.fillMaxSize()) {
        TextButton(onClick = addPlace) { Text("Pair a workspace") }
    }
    val state by ws.state.collectAsStateWithLifecycle()
    val preset = LocalDusk.current.home
    val haze = remember { HazeState() }
    val placeId = ws.saved.place.id
    val layout by remember(placeId) { model.homeLayout(placeId) }.collectAsStateWithLifecycle(HomeLayout())
    val lists = remember(state.bots, state.rooms, layout) { homeLists(state, layout) }
    val home = remember(ws) { HomeControl() }
    SideEffect {
        home.pinnedRooms = layout.pinnedRooms
        home.pinnedCount = lists.pinned.size
        home.chatCount = lists.chats.size
        home.pinRoom = { roomId, on -> model.saveHomeLayout(placeId, layout.pin(roomId, on)) }
        home.openProfile = openProfile
    }
    val saveOrder = { order: List<String> ->
        model.saveHomeLayout(placeId, layout.moved(lists.keys, order))
        ws.reorder(order.filterNot { it.startsWith(HomeLayout.ROOM) })
    }
    BackHandler(enabled = home.selecting || home.reordering != null) { home.clear(); home.reordering = null }
    val group = home.reordering?.takeIf { (if (it == Reorder.Pinned) lists.pinned else lists.chats).size > 1 }
    val moving = if (group == Reorder.Pinned) lists.pinned else lists.chats
    val reorder = remember(group, moving.map { it.key }.toSet()) { ReorderState(moving.map { it.key }) }
    val stop = { home.reordering = null }
    val context = LocalContext.current
    val shortcutBots = lists.pinned.mapNotNull { (it as? ChatEntry.OfBot)?.bot }
    val appContext = context.applicationContext
    LaunchedEffect(placeId, shortcutBots.map { it.id to it.name }) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { publishShortcuts(appContext, shortcutBots) } }
    val open: (Bot) -> Unit = { bot -> openBot(bot.id) }
    val placeList = places?.places?.map { it.place.id to it.shown }.orEmpty()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val collapsed by remember(placeId) { model.settings.collapsedFolders(placeId) }.collectAsStateWithLifecycle(emptySet())
    val tonal = preset == Preset.Tonal
    val ground = if (tonal && !LocalDusk.current.dark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.background

    CompositionLocalProvider(LocalHome provides home, LocalHaze provides haze) {
    Box(Modifier.fillMaxSize().background(ground).testTag("home")) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(haze),
            contentPadding = PaddingValues(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 112.dp,
            ),
        ) {
            item(key = "header") {
                if (tonal) TonalHeader(ws.saved.shown, state.link, placeList, ws.saved.place.id, account.photo, model::switchTo, addPlace, openSettings, createBot)
                else FlatHeader(
                    if (preset == Preset.Ink) FlatStyle.Ink else FlatStyle.Pixel,
                    ws.saved.shown, state.link, placeList, ws.saved.place.id, account.photo, model::switchTo, addPlace, openSettings, createBot,
                )
            }
            item { ConnectionBanner(state.link, ws.saved.shown, ws::retry, ws::wake) }
            if (state.link is Link.Asleep || state.link is Link.Offline || state.link is Link.Limited || state.link is Link.Gone) item(key = "recovery") {
                val spec = recoverySpecFor(state.link, ws.saved.shown, ws::wake, ws::retry, addPlace)
                if (spec != null) Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp)
                        .testTag("home.recovery"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(spec.headline, style = MaterialTheme.typography.titleMedium)
                    Text(spec.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = spec.action) { Text(spec.actionLabel) }
                        if (placeList.size > 1) OutlinedButton(onClick = openSettings) { Text("Workspaces") }
                    }
                }
            }
            if (shared != null) item {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Share, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Spacer(Modifier.width(10.dp))
                    Text("Pick a bot to send what you shared", Modifier.weight(1f), color = MaterialTheme.colorScheme.onTertiaryContainer)
                    TextButton(onClick = { model.takeShared() }) { Text("Cancel") }
                }
            }
            if (!state.loaded) {
                item { Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
            } else if (state.bots.isEmpty()) {
                item {
                    Empty("No bots yet", "Make your first bot and it shows up here and on the computer.") {
                        TextButton(onClick = createBot) { Text("New bot") }
                    }
                }
            } else {
                val toggle: (String) -> Unit = { name -> scope.launch { model.settings.toggleFolderCollapsed(placeId, name) } }
                val enter = { room: Room -> openRoom(room.id) }
                if (group == Reorder.Pinned) reorderRows("Drag to reorder pinned", moving, state, reorder, saveOrder, stop)
                val tiles = if (group == Reorder.Pinned) emptyList() else lists.pinned
                val chats = if (group == Reorder.Chats) emptyList() else lists.chats
                when (preset) {
                    Preset.Tonal -> tonalHome(state, tiles, chats, collapsed, toggle, open, enter)
                    Preset.Amoled -> flatHome(FlatStyle.Pixel, state, tiles, chats, collapsed, toggle, open, enter)
                    Preset.Ink -> flatHome(FlatStyle.Ink, state, tiles, chats, collapsed, toggle, open, enter)
                }
                if (group == Reorder.Chats) reorderRows("Drag to reorder chats", moving, state, reorder, saveOrder, stop)
            }
        }
        if (home.selecting) SelectionBar(ws, state, home, Modifier.align(Alignment.BottomCenter))
        else SearchBar(preset, openSearch, Modifier.align(Alignment.BottomCenter))
    }
    home.movingBot?.let { bot ->
        var newFolder by remember(bot.id) { mutableStateOf("") }
        GlassDialog(
            "Move ${bot.name} to folder",
            onDismiss = { home.movingBot = null },
            confirm = DialogAction("Create & move", "home.move.create") {
                val target = newFolder.trim()
                if (target.isNotEmpty()) {
                    home.movingBot = null
                    scope.launch {
                        runCatching { ws.client?.moveBotsToSection(target, listOf(bot.id)) }
                            .onSuccess { snackbar.showSnackbar("Moved ${bot.name} to $target") }
                            .onFailure { snackbar.showSnackbar(it.message ?: "Couldn't move bot") }
                    }
                }
            },
            dismiss = DialogAction("Cancel") { home.movingBot = null },
            tag = "home.move.dialog",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (bot.section != null) {
                    TextButton(onClick = {
                        home.movingBot = null
                        scope.launch { runCatching { ws.client?.moveBotsToSection("", listOf(bot.id)) } }
                    }) { Text("Remove from folder") }
                }
                state.sections.forEach { sec ->
                    TextButton(onClick = {
                        home.movingBot = null
                        scope.launch {
                            runCatching { ws.client?.moveBotsToSection(sec, listOf(bot.id)) }
                                .onSuccess { snackbar.showSnackbar("Moved ${bot.name} to $sec") }
                        }
                    }) { Text(if (bot.section == sec) "$sec (current)" else sec) }
                }
                DialogField(newFolder, { newFolder = it.take(60) }, "New folder name")
            }
        }
    }
    home.newRoom?.let { chosen ->
        NewRoomSheet(ws, state.bots.filter { !it.hidden }, chosen, onDismiss = { home.newRoom = null }) { room ->
            home.newRoom = null
            openRoom(room.id)
        }
    }
    }
}

@Composable
fun PlaceMenu(expanded: Boolean, places: List<Pair<String, String>>, active: String, switchTo: (String) -> Unit, addPlace: () -> Unit, onDismiss: () -> Unit) {
    GlassDropdown(expanded, onDismiss, tag = "home.places") {
        listOf(MenuHeader("Workspaces")) +
            places.map { (id, name) -> MenuAction(name, null, "home.place.$id", selected = id == active) { switchTo(id) } } +
            listOf(MenuDivider, MenuAction("Pair another workspace", Icons.Rounded.Add, "home.place.add") { addPlace() })
    }
}

@Composable
fun BotMenu(bot: Bot, expanded: Boolean, onDismiss: () -> Unit) {
    val model = LocalModel.current
    val home = LocalHome.current
    val context = LocalContext.current
    GlassDropdown(expanded, onDismiss, tag = "home.bot.menu") {
        val ws = model.workspace.value ?: return@GlassDropdown emptyList()
        listOfNotNull(
            MenuAction(if (bot.pinned) "Unpin" else "Pin to the top", Icons.Rounded.PushPin, "home.bot.pin") {
                ws.patchBot(bot.id, buildJsonObject { put("pinned", JsonPrimitive(!bot.pinned)) })
            },
            MenuAction(if (bot.unread) "Mark as read" else "Mark as unread", if (bot.unread) Icons.Rounded.MarkChatRead else Icons.Rounded.MarkChatUnread, "home.bot.unread") {
                if (bot.unread) ws.act { it.markRead(bot.id, null, bot.threadId) }
                else ws.patchBot(bot.id, buildJsonObject { put("unread", JsonPrimitive(true)) })
            },
            reorderAction(home, bot.pinned, "home.bot.reorder"),
            if (!bot.pinned) MenuAction("Select", Icons.Rounded.CheckCircle, "home.bot.select") { home.toggle(bot.id) } else null,
            MenuAction("Move to folder", Icons.Rounded.Folder, "home.bot.folder") { home.movingBot = bot },
            MenuAction("Open profile", Icons.Rounded.Person, "home.bot.profile") { home.openProfile(bot.id) },
            MenuAction("Copy desktop link", Icons.AutoMirrored.Rounded.OpenInNew, "home.bot.desktop") {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("DuskBot link", "duskbot://bot/${bot.id}?thread=${bot.threadId}"))
            },
            MenuDivider,
            MenuAction("New room with ${bot.name}", Icons.Rounded.GroupAdd, "home.bot.room") { home.newRoom = setOf(bot.id) },
        )
    }
}

private fun reorderAction(home: HomeControl, pinned: Boolean, tag: String): MenuAction? = when {
    pinned && home.pinnedCount > 1 -> MenuAction("Reorder pinned", Icons.Rounded.SwapVert, tag) { home.reordering = Reorder.Pinned }
    !pinned && home.chatCount > 1 -> MenuAction("Reorder chats", Icons.Rounded.SwapVert, tag) { home.reordering = Reorder.Chats }
    else -> null
}

fun Room.members(state: WorkspaceState): List<Bot> = memberIds.mapNotNull { id -> state.bots.firstOrNull { it.id == id } }

fun Room.title(members: List<Bot>): String = name.ifBlank { members.joinToString { it.name } }

/** A room's hold menu. Its pin is this phone's own: the workspace keeps no pins for rooms. */
@Composable
fun RoomMenu(room: Room, expanded: Boolean, onDismiss: () -> Unit) {
    val model = LocalModel.current
    val home = LocalHome.current
    val pinned = room.id in home.pinnedRooms
    GlassDropdown(expanded, onDismiss, tag = "home.room.menu") {
        val ws = model.workspace.value ?: return@GlassDropdown emptyList()
        listOfNotNull(
            MenuAction(if (pinned) "Unpin" else "Pin to the top", Icons.Rounded.PushPin, "home.room.pin") { home.pinRoom(room.id, !pinned) },
            if (room.unread) MenuAction("Mark as read", Icons.Rounded.MarkChatRead, "home.room.read") { ws.act { it.markRead(null, room.id, room.threadId) } } else null,
            reorderAction(home, pinned, "home.room.reorder"),
            if (!pinned) MenuAction("Select", Icons.Rounded.CheckCircle, "home.room.select") { home.toggle("${HomeLayout.ROOM}${room.id}") } else null,
        )
    }
}

/**
 * The floating search bar, frosted over the list as it scrolls under: AMOLED Pixel's dark glass pill, Tonal Expressive's
 * taller tinted pill with its icon in a tonal well, Quiet Ink's slimmer outlined one.
 */
@Composable
private fun SearchBar(style: Preset, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val height = when (style) { Preset.Tonal -> 64.dp; Preset.Ink -> 52.dp; Preset.Amoled -> 60.dp }
    val shape = RoundedCornerShape(height / 2)
    Box(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 18.dp)) {
        Row(
            Modifier.fillMaxWidth().height(height).pressScale(press, 0.98f).glass(shape, elevated = style != Preset.Ink, style = style)
                .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick)
                .padding(start = if (style == Preset.Tonal) 10.dp else 20.dp, end = 20.dp)
                .testTag("home.search"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (style == Preset.Tonal) Box(Modifier.size(44.dp).background(scheme.secondaryContainer.copy(alpha = 0.72f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Search, null, tint = scheme.onSecondaryContainer)
            } else Icon(Icons.Rounded.Search, null, Modifier.size(if (style == Preset.Ink) 20.dp else 24.dp), tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                if (style == Preset.Ink) "Search" else "Search chats and messages",
                style = if (style == Preset.Ink) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}

private data class RecoverySpec(val headline: String, val detail: String, val actionLabel: String, val action: () -> Unit)

private fun recoverySpecFor(link: Link, shown: String, wake: () -> Unit, retry: () -> Unit, addPlace: () -> Unit): RecoverySpec? = when (link) {
    Link.Asleep -> RecoverySpec("Workspace is paused", "$shown is asleep to save resources. Wake it now to resume chatting.", "Wake now", wake)
    is Link.Offline -> RecoverySpec("Workspace unreachable", link.reason, "Retry connection", retry)
    is Link.Limited -> RecoverySpec("Wake rate-limited", "This Cloud was woken too frequently recently. Try again shortly.", "Retry", retry)
    Link.Gone -> RecoverySpec("Workspace unavailable", "$shown was deleted or removed.", "Switch workspace", addPlace)
    else -> null
}
