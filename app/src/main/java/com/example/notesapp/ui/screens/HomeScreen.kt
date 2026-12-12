package com.example.notesapp.ui.screens

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.example.notesapp.R
import com.example.notesapp.data.Note
import com.example.notesapp.ui.components.EmptyState
import com.example.notesapp.ui.components.NoteCard
import com.example.notesapp.ui.components.NoteDissolveBurst
import com.example.notesapp.ui.components.NoteDissolveParticles
import com.example.notesapp.ui.components.SearchBar
import com.example.notesapp.ui.screens.home.HomeBottomBar
import com.example.notesapp.ui.screens.home.HomeNoteSheet
import com.example.notesapp.ui.screens.home.HomeSelectionBar
import com.example.notesapp.ui.viewmodel.NotesViewModel
import com.example.notesapp.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

/**
 * 搜索栏占位高度：OutlinedTextField 默认 56dp + SearchBar 自身上下各 8dp 内边距 = 72dp。
 * 列表顶部留白与此保持一致，避免硬编码数值分散在各处导致错位。
 */
private val SearchBarHeight = 72.dp

/**
 * 底部滑块行占位高度：滑块 44dp + 上下外边距 16dp*2 = 76dp。
 * 用于 Snackbar 抬升与空状态底部避让，避免提示被滑块遮挡。
 */
private val BottomBarHeight = 76.dp

/**
 * 首页：搜索 + 笔记瀑布流 + 类型切换滑块 + 多选删除。
 * 本文件只负责「骨架组合」；多选逻辑、底部菜单、底部栏分别在
 * [HomeSelectionBar] / [HomeNoteSheet] / [HomeBottomBar]。
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun HomeScreen(
    viewModel: NotesViewModel,
    settingsViewModel: SettingsViewModel,
    /** 共享元素包装器：给每张卡片套上 sharedBounds（key 为 "note_<id>"） */
    sharedElement: @Composable (String, @Composable (androidx.compose.ui.Modifier) -> Unit) -> Unit = { _, content -> content(androidx.compose.ui.Modifier) },
    /** 打开笔记：附带卡片中心的屏幕比例，供编辑页「从哪来回哪去」展开动画使用 */
    onNoteClick: (Long, Float, Float, Float, Float) -> Unit,
    onAddClick: (Float, Float) -> Unit,
    onSettingsClick: () -> Unit,
    onTrashClick: () -> Unit
) {
    val context = LocalContext.current
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val searchQuery = viewModel.currentSearchQuery
    val noteType by viewModel.noteType.collectAsStateWithLifecycle()

    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
    val cardRadius by settingsViewModel.cardRadius.collectAsStateWithLifecycle()
    val cardShadow by settingsViewModel.cardShadow.collectAsStateWithLifecycle()
    val cardTransparency by settingsViewModel.cardTransparency.collectAsStateWithLifecycle()
    val isDark = when (themeMode) {
        com.example.notesapp.data.ThemeMode.LIGHT -> false
        com.example.notesapp.data.ThemeMode.DARK -> true
        com.example.notesapp.data.ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // ===== 多选模式 =====
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    // 长按选中的笔记，用于底部弹窗
    var sheetNote by remember { mutableStateOf<Note?>(null) }

    // 底部栏显隐状态（只管多选模式的进/出）。
    //
    // ⚠️ 不要再用 remember(replayKey) 之类的 key 重建（v3.11.2 移除）：
    // 返回首页时重建会把 TransitionState 打回 false → 底栏先**瞬间消失**，
    // 再叠加首页整体的 homePopEnter 淡入与底栏自己的 fadeIn，
    // 同一次返回被淡入两遍，观感就是「底部滑块和 + 按钮闪一下」。
    // 底栏是常驻元素，返回时本就不该重播任何入场动画。
    val bottomBarVisible = remember { MutableTransitionState(true) }

    // ===== 删除时的粒子飘散（参考系统通知消散效果）=====
    // cardBounds：每张卡片在 root 坐标系中的矩形，删除时据此确定粒子爆发的区域。
    // 用普通 mutableMap 保存即可：只在删除瞬间读取，不需要参与重组。
    val cardBounds = remember { mutableMapOf<Long, Rect>() }
    // 清理已删除笔记的位置缓存。
    // ⚠️ 不能订阅 notes 整体做 retainAll：搜索过滤会临时缩小列表，
    // 那时清掉的位置缓存会导致共享元素动画找不到起点。
    // 改为跟随 viewModel.allActiveNotes（不受搜索过滤影响）求差集，
    // 只在笔记真正被删除（或回收）时才移除条目。
    val allNotesForBounds by viewModel.allActiveNotes.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(allNotesForBounds) {
        val aliveIds = allNotesForBounds.mapTo(HashSet()) { it.id }
        cardBounds.keys.retainAll(aliveIds)
    }
    // 粒子覆盖层自身在 root 坐标系中的原点，用于把卡片矩形换算到覆盖层本地坐标
    var particleOrigin by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableFloatStateOf(1f) }
    var rootHeightPx by remember { mutableFloatStateOf(1f) }
    val localView = androidx.compose.ui.platform.LocalView.current
    val windowWidthPx = localView.width.coerceAtLeast(1).toFloat()
    val windowHeightPx = localView.height.coerceAtLeast(1).toFloat()
    var dissolveBursts by remember { mutableStateOf<List<NoteDissolveBurst>>(emptyList()) }
    var dissolveSeq by remember { mutableStateOf(0L) }

    /**
     * 在卡片当前位置生成一次粒子飘散（纯视觉，不影响删除/撤销的数据流）。
     * @param direction 飘散主方向：-1 = 左滑删除（向左飘）、+1 = 右滑删除（向右飘）、
     *        0 = 其他删除入口（四周均匀飘散）
     */
    fun spawnDissolve(noteId: Long, direction: Int = 0) {
        val bounds = cardBounds[noteId] ?: return
        val origin = particleOrigin
        dissolveSeq += 1
        dissolveBursts = dissolveBursts + NoteDissolveBurst(
            id = dissolveSeq,
            direction = direction,
            area = Rect(
                left = bounds.left - origin.x,
                top = bounds.top - origin.y,
                right = bounds.right - origin.x,
                bottom = bounds.bottom - origin.y
            )
        )
    }

    fun deleteWithUndo(note: Note, message: String, direction: Int = 0) {
        spawnDissolve(note.id, direction)
        viewModel.deleteNote(note)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDelete(note)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (selectionMode) "已选 ${selectedIds.size} 项"
                        else stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Medium),
                        color = if (selectionMode) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.animateContentSize(animationSpec = tween(250))
                    )
                },
                actions = {
                    if (selectionMode) {
                        // 退出选择模式
                        IconButton(onClick = {
                            selectionMode = false
                            selectedIds = emptySet()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "取消",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    } else {
                        // 进入编辑/选择模式
                        IconButton(onClick = { selectionMode = true }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "编辑",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        // 回收站入口：作为共享元素起点，点开时从这里放大到全屏
                        sharedElement("trash_icon") { trashModifier ->
                            IconButton(onClick = onTrashClick, modifier = trashModifier) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = stringResource(R.string.trash),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        // 设置入口：同样作为共享元素起点
                        sharedElement("settings_icon") { settingsModifier ->
                            IconButton(onClick = onSettingsClick, modifier = settingsModifier) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = stringResource(R.string.settings),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (selectionMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.background,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = if (selectionMode) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onBackground
                )
            )
        },
        snackbarHost = {
            // 向上抬升，避开底部切换滑块（滑块 44dp + 上下 16dp*2 外边距），
            // 与 BottomBarHeight 保持一致，避免提示被滑块遮挡。
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = BottomBarHeight)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 搜索栏固定为顶部浮层：抬高层级，避免列表向上滚动时卡片文字从下方穿透。
            // 自身用半透明玻璃底色（见 SearchBar），既遮挡穿透内容又保留壁纸观感。
            SearchBar(
                query = searchQuery,
                onQueryChange = viewModel::onSearchQueryChange,
                isDark = isDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
            )

            if (notes.isEmpty()) {
                EmptyState(
                    modifier = Modifier
                        .fillMaxSize()
                        // 上下同时避让搜索栏与底部滑块，使空状态在剩余区域内居中
                        .padding(top = SearchBarHeight + 16.dp, bottom = BottomBarHeight)
                )
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(160.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = SearchBarHeight + 12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 8.dp
                ) {
                    items(notes, key = { it.id }) { note ->
                        // 用一层 Box 记录卡片位置（不改 NoteCard 本体），
                        // 删除时据此在卡片原位置生成粒子飘散。
                        // 同时用 sharedElement 给卡片套上 sharedBounds，作为展开动画的起点。
                        sharedElement("note_${note.id}") { sharedModifier ->
                        Box(
                            modifier = sharedModifier
                                // ⚠️ 不再使用 animateItemPlacement()（v3.11.3）：
                                // 列表按 isPinned/updatedAt 排序，退出编辑保存后卡片会
                                // 换位，该修饰符会把换位播成**垂直上浮**动画；若被打开的
                                // 恰好是第一张则位置不变、没有动画——用户看到的
                                // 「退出备忘录有时有上浮动画有时没有」正是它。
                                // 排序语义保留（编辑后置顶），但换位改为即时生效，
                                // 退出时的视觉表现恒定：没有任何额外位移动画。
                                .onGloballyPositioned { coords ->
                                    val pos = coords.positionInRoot()
                                    cardBounds[note.id] = Rect(
                                        left = pos.x,
                                        top = pos.y,
                                        right = pos.x + coords.size.width,
                                        bottom = pos.y + coords.size.height
                                    )
                                }
                        ) {
                            NoteCard(
                                note = note,
                                isDark = isDark,
                                radiusDp = cardRadius,
                                shadowEnabled = cardShadow,
                                selectionMode = selectionMode,
                                isSelected = note.id in selectedIds,
                                transparency = cardTransparency,
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (note.id in selectedIds) {
                                            selectedIds - note.id
                                        } else {
                                            selectedIds + note.id
                                        }
                                    } else {
                                        // 卡片在 **root 坐标系**（与屏幕一致）中的中心与尺寸，
                                        // 换算成相对全屏的比例：编辑页从这个矩形慢慢长到全屏，
                                        // 返回时缩回同一矩形 —— 「从哪来回哪去」。
                                        val bounds = cardBounds[note.id]
                                        val cx = if (bounds != null && bounds.width > 0f)
                                            bounds.center.x / windowWidthPx else 0.5f
                                        val cy = if (bounds != null && bounds.height > 0f)
                                            bounds.center.y / windowHeightPx else 0.5f
                                        val sw = if (bounds != null && bounds.width > 0f)
                                            bounds.width / windowWidthPx else 0.34f
                                        val sh = if (bounds != null && bounds.height > 0f)
                                            bounds.height / windowHeightPx else 0.14f
                                        onNoteClick(
                                            note.id,
                                            cx.coerceIn(0f, 1f), cy.coerceIn(0f, 1f),
                                            sw.coerceIn(0.05f, 1f), sh.coerceIn(0.05f, 1f)
                                        )
                                    }
                                },
                                onLongClick = { sheetNote = note },
                                onSwipeDelete = { direction ->
                                    deleteWithUndo(
                                        note,
                                        context.getString(R.string.note_deleted),
                                        direction
                                    )
                                },
                                onComplete = {
                                    deleteWithUndo(
                                        note,
                                        context.getString(R.string.todo_completed),
                                        direction = 0
                                    )
                                },
                                modifier = Modifier
                            )
                        }
                        } // sharedElement
                    }
                }
            }

            // 底部滑块 + 添加按钮（动画重播逻辑见 HomeBottomBar 的踩坑注释）
            HomeBottomBar(
                visibleState = bottomBarVisible,
                selectionMode = selectionMode,
                noteType = noteType,
                onNoteTypeChange = { viewModel.setNoteType(it) },
                isDark = isDark,
                onAddClick = { onAddClick(0.5f, 0.5f) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // 多选模式下的底部悬浮删除栏
            HomeSelectionBar(
                visible = selectionMode && selectedIds.isNotEmpty(),
                selectedCount = selectedIds.size,
                onClearSelection = { selectedIds = emptySet() },
                onDeleteSelected = {
                    val toDelete = notes.filter { it.id in selectedIds }
                    // 每张被删卡片各生成一次粒子飘散（先取位置，再删数据）
                    toDelete.forEach { note ->
                        spawnDissolve(note.id)
                        viewModel.deleteNote(note)
                    }
                    val count = toDelete.size
                    selectedIds = emptySet()
                    selectionMode = false
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = context.getString(R.string.notes_deleted, count),
                            actionLabel = context.getString(R.string.undo),
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            toDelete.forEach { viewModel.undoDelete(it) }
                        }
                    }
                },
                isDark = isDark,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // 删除笔记时的粒子飘散层：叠在最上层绘制，纯视觉，播完自我回收。
            // onGloballyPositioned 记录本层原点，用于把卡片 root 坐标换算到本地坐标。
            NoteDissolveParticles(
                bursts = dissolveBursts,
                sparkColor = if (isDark) Color.White else Color(0xFF3C3C44),
                onBurstFinished = { id ->
                    dissolveBursts = dissolveBursts.filterNot { it.id == id }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(3f)
                    .onGloballyPositioned {
                        particleOrigin = it.positionInRoot()
                        rootWidthPx = it.size.width.toFloat().coerceAtLeast(1f)
                        rootHeightPx = it.size.height.toFloat().coerceAtLeast(1f)
                    }
            )
        }
    }

    // 长按弹出的底部操作菜单
    HomeNoteSheet(
        note = sheetNote,
        viewModel = viewModel,
        onNoteCopied = {
            sheetNote = null
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = "已复制到剪贴板",
                    duration = SnackbarDuration.Short
                )
            }
        },
        onDismiss = { sheetNote = null }
    )
}
