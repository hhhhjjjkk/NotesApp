package com.example.notesapp.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.notesapp.NotesApplication
import com.example.notesapp.R
import com.example.notesapp.notification.NotificationScheduler
import com.example.notesapp.data.DocumentBlock
import com.example.notesapp.data.RichDocumentCodec
import com.example.notesapp.ui.components.RichDocumentEditor
import com.example.notesapp.ui.screens.editor.EditorBottomBar
import com.example.notesapp.ui.screens.editor.EditorTimePickerDialog
import com.example.notesapp.ui.screens.editor.EditorTitleField
import com.example.notesapp.ui.screens.editor.EditorTopBar
import com.example.notesapp.ui.screens.editor.ReminderBanner
import com.example.notesapp.ui.screens.editor.TrashedBanner
import com.example.notesapp.ui.screens.editor.rememberEditorImagePicker
import com.example.notesapp.ui.screens.editor.rememberEditorReminder
import com.example.notesapp.ui.screens.editor.rememberEditorState
import com.example.notesapp.ui.screens.editor.EditorSaveEffects
import com.example.notesapp.ui.viewmodel.NotesViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/**
 * 编辑页。
 *
 * 组合关系：
 * - [EditorState]：全部可变状态（标题/块列表/颜色/置顶/提醒…），旋转屏存活
 * - [rememberEditorImagePicker]：选图与插入
 * - [rememberEditorReminder]：通知权限、日期/时间选择
 * - [EditorSaveEffects]：返回保存、自动保存、删除
 * - [EditorTopBar] / [EditorBottomBar] / [ReminderBanner]：纯 UI 区块
 *
 * 对外签名与重构前一致：EditorScreen(viewModel, noteId, onBack)。
 */
@Composable
fun EditorScreen(
    viewModel: NotesViewModel,
    noteId: Long,
    onBack: () -> Unit,
    /** 真实明暗主题（用于不透明底色，不能用透明背景色判断） */
    isDarkTheme: Boolean = false,
    /** 共享元素包装器：给详情页根套上 sharedBounds（key 与列表卡片相同） */
    sharedElement: @Composable (String, @Composable (androidx.compose.ui.Modifier) -> Unit) -> Unit = { _, content -> content(androidx.compose.ui.Modifier) },
    expandFrom: androidx.compose.ui.geometry.Rect? = null
) {
    val state = rememberEditorState()
    // 用官方 sharedBounds 后，进入/退出动画由 Navigation 的 AnimatedVisibilityScope
    // 自动管理（云析同款），不再需要手写 closing/进度状态。
    // 只保留「保存完成后才返回」：退场动画在 onBack() 后由 Navigation 自动播放。
    var saveDone by remember { mutableStateOf(false) }
    fun tryPop() {
        if (saveDone) onBack()
    }

    // 内容跟随共享元素边界一起变形（官方 sharedBounds），文字无需自己的动画。
    val bodyFocusRequester = remember { FocusRequester() }
    val titleFocusRequester = remember { FocusRequester() }
    // 显式唤起输入法：Compose 里获得焦点并不等于键盘弹出
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val imageStore = remember(context) {
        (context.applicationContext as NotesApplication).imageStore
    }
    val reminder = rememberEditorReminder(state)
    val (imagePicker, imageLauncher) = rememberEditorImagePicker(state, imageStore)

    val notes by viewModel.allActiveNotes.collectAsStateWithLifecycle()
    val currentType by viewModel.noteType.collectAsStateWithLifecycle()
    val existingNote = remember(noteId, notes) { notes.find { it.id == noteId } }

    // ===== 笔记加载 =====
    // key 含 existingNote：冷启动经通知深链直达编辑页时，allActiveNotes 首帧为空，
    // existingNote 为 null；待 DB 发射、existingNote 变非空后 effect 需重跑加载。
    LaunchedEffect(noteId, existingNote) {
        if (!state.noteLoaded && existingNote != null) {
            state.isTrashedNote = existingNote.isTrashed
            state.loadFrom(
                title = existingNote.title,
                blocks = RichDocumentCodec.decode(existingNote.richContent, existingNote.content),
                color = existingNote.color,
                pinned = existingNote.isPinned,
                reminderAt = existingNote.reminderAt,
                isTrashed = existingNote.isTrashed
            )
        }
    }

    // 数据库直达查询兜底：深链指向回收站笔记时 allActiveNotes 查不到（只含未删除的），
    // 需单独按 id 查询，才能显示「已移入回收站」而不是当作空白笔记。
    LaunchedEffect(noteId, state.noteLoaded) {
        if (!state.noteLoaded && noteId != 0L) {
            val found = viewModel.getNoteById(noteId) ?: return@LaunchedEffect
            state.isTrashedNote = found.isTrashed
            state.loadFrom(
                title = found.title,
                blocks = RichDocumentCodec.decode(found.richContent, found.content),
                color = found.color,
                pinned = found.isPinned,
                reminderAt = found.reminderAt,
                isTrashed = found.isTrashed
            )
        }
    }

    // 新建笔记时自动聚焦正文（交给编辑器按 focusBlockId 挂载并聚焦）
    //
    // ⚠️ 必须等转场结束再聚焦（v3.10.6）：转场期间弹键盘会立刻改变 imePadding，
    // 整页内容同时上移 + 键盘弹出，把打开动画彻底盖掉——用户看到的只有「页面乱跳」，
    // 表现为「打开根本没有动画」。延后到转场时长之后再聚焦，两者互不干扰。
    LaunchedEffect(Unit) {
        if (noteId == 0L) {
            delay(520)
            state.focusBlockId = state.blocks.firstOrNull()?.id
        }
    }

    val save = EditorSaveEffects(
        state = state,
        viewModel = viewModel,
        existingNote = existingNote,
        noteId = noteId,
        currentType = currentType,
        // 顶栏按钮与系统返回手势共用：退场动画由 Navigation 自动处理，此处无需启动动画
        onExitStart = {},
        // 数据落库后才返回；退场共享元素动画由 Navigation 在 pop 后自动播放
        onBack = {
            saveDone = true
            tryPop()
        }
    )

    // 用官方 sharedBounds 把整个详情页根（含背景、顶栏、正文、底栏）作为共享元素，
    // 与列表卡片使用相同 key → Navigation 自动把卡片边界平滑变形到全屏（云析同款）。
    // 进入/退出动画都由 AnimatedVisibilityScope 管理，无需手写 scale/进度状态。
    // ⚠️ v3.14.2 修复「打开编辑页时背景透明、透出首页文字」：
    // 主题 background 恒为透明（壁纸由 MainActivity 的 AppBackground 单独绘制）。
    // 官方 sharedBounds 转场期间，编辑页被提取到 overlay 层，底下透出的是**首页内容**
    // 而不是壁纸层 → 首页文字叠在编辑页上。给编辑页一个不透明底色即可遮住首页；
    // 无壁纸时该底色与 AppBackground 的默认底色一致，视觉无差别。
    val editorBg = if (isDarkTheme) com.example.notesapp.ui.theme.DarkBackground
                   else androidx.compose.ui.graphics.Color(0xFFF7F7F9)
    sharedElement("note_$noteId") { sharedModifier ->
        Scaffold(
            modifier = sharedModifier.fillMaxSize(),
            topBar = {
                EditorTopBar(
                    state = state,
                    isNewNote = noteId == 0L,
                    wordCount = state.wordCount,
                    onBack = { save.saveAndExit(currentType) },
                    onDelete = { save.deleteAndExit() }
                )
            },
            containerColor = editorBg
        ) { padding ->
            val isDark = isDarkTheme

            Column(
                // 注意：这里**不要**加 imePadding —— EditorBottomBar 内部已包含
                // imePadding + navigationBarsPadding，外层再加会叠加两次，
                // 键盘弹出时整页上跳两次。
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // 文字跟随整页一起从卡片放大到全屏，不需要自己的独立位移
                EditorTitleField(
                    title = state.title,
                    onTitleChange = { state.title = it },
                    focusRequester = titleFocusRequester,
                    onRequestKeyboard = {
                        titleFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                )

                // 回收站只读横幅：通知深链可能直达已移入回收站的笔记。
                // 此时禁止编辑保存（避免覆盖回收站状态），提供一键恢复。
                TrashedBanner(
                    state = state,
                    existingNote = existingNote,
                    onRestored = { save.saveAndExit(currentType) }
                )

                ReminderBanner(
                    state = state,
                    onCancel = {
                        // 已调度的闹钟必须同步撤销：只清 reminderAt 的话，
                        // 杀进程后闹钟仍会触发并弹出已取消的提醒。
                        if (noteId > 0L) NotificationScheduler.cancel(context, noteId)
                        state.reminderAt = 0L
                    }
                )

                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    RichDocumentEditor(
                        blocks = state.blocks,
                        onBlocksChange = { state.blocks = it },
                        // 图片块拖动重排：与目标位置的相邻块交换，文字自动让位不被覆盖。
                        onReorderImage = { imageId, direction ->
                            val list = state.blocks.toMutableList()
                            val from = list.indexOfFirst { it.id == imageId }
                            val to = from + direction
                            if (from >= 0 && to in list.indices) {
                                val moved = list.removeAt(from)
                                list.add(to, moved)
                                state.blocks = list
                            }
                        },
                        imageStore = imageStore,
                        onAddTextAfterImage = { imageId -> imagePicker.insertTextAfterImage(imageId) },
                        onInsertImageBefore = { imageId -> imagePicker.insertBefore(imageLauncher, imageId) },
                        onBlankAreaClick = {
                            val lastTextBlock = state.blocks.lastOrNull() as? DocumentBlock.Text
                            val targetBlock = lastTextBlock ?: DocumentBlock.text("")
                            if (lastTextBlock == null) {
                                state.blocks = state.blocks + targetBlock
                            }
                            state.focusBlockId = targetBlock.id
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
                        textColor = MaterialTheme.colorScheme.onBackground,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        hintText = stringResource(R.string.content_hint),
                        focusBlockId = state.focusBlockId,
                        focusRequester = bodyFocusRequester
                    )
                }

                EditorBottomBar(
                    isDark = isDark,
                    selectedColor = state.selectedColor,
                    onColorSelected = { state.selectedColor = it },
                    onInsertImage = { imagePicker.requestInsert(imageLauncher, state.blocks.size) },
                    hasReminder = state.reminderAt > 0L,
                    onAlarmClick = {
                        // 再次点击 = 取消：先撤销已调度闹钟，再走控制器的取消逻辑
                        if (state.reminderAt > 0L && noteId > 0L) {
                            NotificationScheduler.cancel(context, noteId)
                        }
                        reminder.onAlarmClicked()
                    },
                    // 保持原设计：底栏悬浮贴在 Column 底部（原先用 align(BottomCenter)，
                    // 但那时它在 BoxScope 里；现在放进 Column，用 fillMaxWidth 贴底即可）
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    EditorTimePickerDialog(controller = reminder)
}