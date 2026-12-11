package com.example.notesapp.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.notesapp.R
import com.example.notesapp.data.ThemeColor
import com.example.notesapp.data.ThemeMode
import com.example.notesapp.ui.theme.toComposeColor
import com.example.notesapp.ui.components.PreviewCard
import com.example.notesapp.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    sharedElement: @Composable (String, @Composable (androidx.compose.ui.Modifier) -> Unit) -> Unit = { _, content -> content(androidx.compose.ui.Modifier) }
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val themeColor by viewModel.themeColor.collectAsStateWithLifecycle()
    val cardRadius by viewModel.cardRadius.collectAsStateWithLifecycle()
    val cardShadow by viewModel.cardShadow.collectAsStateWithLifecycle()
    val cardTransparency by viewModel.cardTransparency.collectAsStateWithLifecycle()
    val backgroundUri by viewModel.backgroundUri.collectAsStateWithLifecycle()
    val backgroundDim by viewModel.backgroundDim.collectAsStateWithLifecycle()
    val animSpeed by viewModel.animSpeed.collectAsStateWithLifecycle()
    val quietHours by viewModel.quietHours.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isSystemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemDark
    }
    // 共享元素转场期间页面被提到 overlay 层，透明背景会透出首页内容；
    // 用不透明底色遮住（颜色与 AppBackground 默认底色一致，视觉无差别）。
    val opaqueBg = if (isDark) com.example.notesapp.ui.theme.DarkBackground
                   else androidx.compose.ui.graphics.Color(0xFFF7F7F9)

    sharedElement("settings_icon") { sharedModifier ->
    Scaffold(
        modifier = sharedModifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Medium)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = opaqueBg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            PreviewCard(
                isDark = isDark,
                radiusDp = cardRadius,
                shadowEnabled = cardShadow
            )

            Spacer(modifier = Modifier.height(24.dp))

            SettingsSectionTitle(stringResource(R.string.theme))
            ThemeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            role = Role.RadioButton
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = themeMode == mode,
                        onClick = null
                    )
                    Text(
                        text = when (mode) {
                            ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                            ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            SettingsSectionTitle(stringResource(R.string.theme_color))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThemeColor.entries.forEach { color ->
                    val composeColor = color.toComposeColor()
                    val isSelected = themeColor == color
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(composeColor)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable { viewModel.setThemeColor(color) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            SettingsSectionTitle(stringResource(R.string.card_radius))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf(8, 12, 16).forEach { radius ->
                    val isSelected = cardRadius == radius
                    Box(
                        modifier = Modifier
                            .size(56.dp, 40.dp)
                            .clip(RoundedCornerShape(radius.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(radius.dp)
                            )
                            .clickable { viewModel.setCardRadius(radius) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${radius}dp",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            SettingsSectionTitle(stringResource(R.string.card_shadow))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShadowOption(
                    label = stringResource(R.string.shadow_flat),
                    selected = !cardShadow,
                    onClick = { viewModel.setCardShadow(false) }
                )
                ShadowOption(
                    label = stringResource(R.string.shadow_elevated),
                    selected = cardShadow,
                    onClick = { viewModel.setCardShadow(true) }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // 笔记卡片透明度：让自定义背景图透过卡片显示
            SettingsSectionTitle(stringResource(R.string.card_transparency))
            // 本地缓存滑块值，拖动时不立即写 DataStore，松手时再写，避免每帧 IO
            var localCardTransparency by remember(cardTransparency) { mutableStateOf(cardTransparency) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.card_transparency),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${(localCardTransparency * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = localCardTransparency,
                onValueChange = { localCardTransparency = it },
                onValueChangeFinished = { viewModel.setCardTransparency(localCardTransparency) },
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp)
            )
            Text(
                text = stringResource(R.string.card_transparency_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // 动画速度：调节页面过渡和滑块动画的快慢
            SettingsSectionTitle(stringResource(R.string.anim_speed))
            var localAnimSpeed by remember(animSpeed) { mutableStateOf(animSpeed) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.anim_speed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${(localAnimSpeed * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = localAnimSpeed,
                onValueChange = { localAnimSpeed = it },
                onValueChangeFinished = { viewModel.setAnimSpeed(localAnimSpeed) },
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp)
            )
            Text(
                text = stringResource(R.string.anim_speed_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // 提醒免打扰：设定时段内到点的提醒直接跳过
            QuietHoursSection(
                quiet = quietHours,
                onChange = { viewModel.setQuietHours(it) }
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // 自定义背景图：从图库选择图片作为全局背景，叠加遮罩保证可读性
            SettingsSectionTitle(stringResource(R.string.custom_background))

            // 图片选择器：使用 OpenDocument 获取持久化读权限，重启后仍可访问
            val pickImageLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    viewModel.setBackgroundUri(uri.toString())
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShadowOption(
                    label = stringResource(R.string.background_pick_image),
                    selected = backgroundUri != null,
                    onClick = { pickImageLauncher.launch(arrayOf("image/*")) }
                )
                ShadowOption(
                    label = stringResource(R.string.background_clear),
                    selected = backgroundUri == null,
                    onClick = { viewModel.setBackgroundUri(null) }
                )
            }

            // 当前背景状态提示
            Text(
                text = if (backgroundUri != null) stringResource(R.string.background_set_hint)
                else stringResource(R.string.background_default_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )

            // 背景透明度滑块：仅在有自定义背景时显示
            if (backgroundUri != null) {
                Spacer(modifier = Modifier.height(16.dp))
                var localBackgroundDim by remember(backgroundDim) { mutableStateOf(backgroundDim) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.background_opacity),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${(localBackgroundDim * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = localBackgroundDim,
                    onValueChange = { localBackgroundDim = it },
                    onValueChangeFinished = { viewModel.setBackgroundDim(localBackgroundDim) },
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 4.dp)
                )
                Text(
                    text = stringResource(R.string.background_opacity_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                )
            }
        }
    }
    } // sharedElement
}


/**
 * 提醒免打扰区块。
 *
 * 两种模式共用起止时间编辑器：
 * - [QuietHours.Mode.DAILY] 只显示时刻，星期行隐藏
 * - [QuietHours.Mode.RANGE] 额外显示起止星期
 *
 * 所有修改立即回写（[onChange]），无需额外「保存」按钮——与设置页其他项一致。
 */
@Composable
private fun QuietHoursSection(
    quiet: com.example.notesapp.notification.QuietHours,
    onChange: (com.example.notesapp.notification.QuietHours) -> Unit
) {
    val weekdays = listOf(
        stringResource(R.string.weekday_monday),
        stringResource(R.string.weekday_tuesday),
        stringResource(R.string.weekday_wednesday),
        stringResource(R.string.weekday_thursday),
        stringResource(R.string.weekday_friday),
        stringResource(R.string.weekday_saturday),
        stringResource(R.string.weekday_sunday)
    )

    SettingsSectionTitle(stringResource(R.string.quiet_hours))

    // 启用开关
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.quiet_hours_enabled),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Switch(
            checked = quiet.enabled,
            onCheckedChange = { onChange(quiet.copy(enabled = it)) }
        )
    }

    Text(
        text = stringResource(R.string.quiet_hours_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )

    if (!quiet.enabled) return

    // 模式选择
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ShadowOption(
            label = stringResource(R.string.quiet_mode_daily),
            selected = quiet.mode == com.example.notesapp.notification.QuietHours.Mode.DAILY
        ) {
            onChange(quiet.copy(mode = com.example.notesapp.notification.QuietHours.Mode.DAILY))
        }
        ShadowOption(
            label = stringResource(R.string.quiet_mode_range),
            selected = quiet.mode == com.example.notesapp.notification.QuietHours.Mode.RANGE
        ) {
            onChange(quiet.copy(mode = com.example.notesapp.notification.QuietHours.Mode.RANGE))
        }
    }

    val showDay = quiet.mode == com.example.notesapp.notification.QuietHours.Mode.RANGE

    // 起止时间编辑
    QuietEdgeRow(
        label = stringResource(R.string.quiet_start),
        dayIndex = quiet.startDay,
        hour = quiet.startHour,
        minute = quiet.startMinute,
        weekdays = weekdays,
        showDay = showDay,
        onDayChange = { onChange(quiet.copy(startDay = it)) },
        onTimeChange = { h, m -> onChange(quiet.copy(startHour = h, startMinute = m)) }
    )
    QuietEdgeRow(
        label = stringResource(R.string.quiet_end),
        dayIndex = quiet.endDay,
        hour = quiet.endHour,
        minute = quiet.endMinute,
        weekdays = weekdays,
        showDay = showDay,
        onDayChange = { onChange(quiet.copy(endDay = it)) },
        onTimeChange = { h, m -> onChange(quiet.copy(endHour = h, endMinute = m)) }
    )

    // 摘要
    val fmt: (Int, Int) -> String = { h, m -> "%02d:%02d".format(h, m) }
    val summary = if (quiet.durationMinutes() == 0) {
        stringResource(R.string.quiet_empty_range)
    } else if (showDay) {
        stringResource(
            R.string.quiet_summary_range,
            weekdays[quiet.startDay - 1], fmt(quiet.startHour, quiet.startMinute),
            weekdays[quiet.endDay - 1], fmt(quiet.endHour, quiet.endMinute)
        )
    } else {
        stringResource(
            R.string.quiet_summary_daily,
            fmt(quiet.startHour, quiet.startMinute),
            fmt(quiet.endHour, quiet.endMinute)
        )
    }
    Text(
        text = summary,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp)
    )
}

/**
 * 一个「起」或「止」的编辑器：可选星期 + 时分。
 * 时分用 Material3 TimePicker 弹窗，星期用一排可滚动的小按钮。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietEdgeRow(
    label: String,
    dayIndex: Int,
    hour: Int,
    minute: Int,
    weekdays: List<String>,
    showDay: Boolean,
    onDayChange: (Int) -> Unit,
    onTimeChange: (Int, Int) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(start = 4.dp, top = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "%02d:%02d".format(hour, minute),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showPicker = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        if (showDay) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                weekdays.forEachIndexed { index, name ->
                    val selected = dayIndex == index + 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { onDayChange(index + 1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = name.take(2),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        val state = androidx.compose.material3.rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = true
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    onTimeChange(state.hour, state.minute)
                    showPicker = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            text = {
                androidx.compose.material3.TimePicker(state = state)
            }
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@Composable
private fun ShadowOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
