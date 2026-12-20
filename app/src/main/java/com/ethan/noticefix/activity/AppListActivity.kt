package com.ethan.noticefix.activity

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import com.ethan.noticefix.R
import com.ethan.noticefix.bean.AppInfo4View
import com.ethan.noticefix.bean.CustomIconBean
import com.ethan.noticefix.dao.AppUtil
import com.ethan.noticefix.dao.CustomIconDao
import com.ethan.noticefix.dao.IconLibDao
import com.ethan.noticefix.ui.theme.NoticeFixTheme
import com.ethan.noticefix.utils.ImageTools
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppListActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NoticeFixTheme {
                AppListScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppListScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // 图标解码缓存: 列表滚动时避免重复解码 Drawable (解码是全尺寸的, 很耗时)
    val iconCache = remember {
        object : LruCache<String, Bitmap>(16 * 1024 * 1024) { // 16MB
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.byteCount
            }
        }
    }
    var refreshKey by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    // 是否显示系统应用, 默认关闭
    var showSystemApps by remember { mutableStateOf(false) }
    // 异步加载应用列表, 避免打开界面时阻塞主线程卡顿
    val allApps by produceState<List<AppInfo4View>?>(initialValue = null, refreshKey) {
        value = withContext(Dispatchers.IO) { AppUtil.getApps4View(context, true) }
    }
    
    val filteredApps = remember(searchQuery, allApps, showSystemApps) {
        val source = allApps ?: emptyList()
        // 按需过滤系统应用
        val filtered = if (showSystemApps) source else source.filter { !it.isSystem }
        // 按首字母(A-Z)排序, 中文按拼音排序, 已定制的应用置顶
        val collator = java.text.Collator.getInstance(java.util.Locale.CHINA)
        val sorted = filtered.sortedWith { a, b ->
            val aCustom = a.customIcon != null || a.customIconColor != null || a.libIcon != null
            val bCustom = b.customIcon != null || b.customIconColor != null || b.libIcon != null
            if (aCustom != bCustom) {
                if (aCustom) -1 else 1
            } else {
                collator.compare(a.AppName, b.AppName)
            }
        }
        if (searchQuery.isEmpty()) sorted
        else sorted.filter {
            it.AppName.contains(searchQuery, ignoreCase = true) ||
            it.AppPkg.contains(searchQuery, ignoreCase = true)
        }
    }

    var selectedApp by remember { mutableStateOf<AppInfo4View?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSheet by remember { mutableStateOf(false) }
    // 全屏遮罩可见性: 与 sheet 的显示/收起动画同步触发, 保证状态栏与主体压暗一致
    var scrimVisible by remember { mutableStateOf(false) }

    var pendingImageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val scope = rememberCoroutineScope()

    fun dismissSheet() {
        if (!showSheet) return
        scope.launch {
            scrimVisible = false          // 全屏遮罩立即开始淡出
            sheetState.hide()             // sheet 收起动画同时进行
            showSheet = false
            pendingImageBitmap = null
        }
    }

    // 拖拽/下滑关闭时, ModalBottomSheet 内部先播完收起动画才回调 onDismissRequest,
    // 导致遮罩在弹窗退完后才开始淡出。
    // 监听 sheet 的目标状态(targetValue 在拖拽过程中实时变化), 双向同步:
    // 目标变 Hidden(准备收起) → 遮罩淡出; 拖回去(目标回 Expanded) → 遮罩恢复
    LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.targetValue }
            .distinctUntilChanged()
            .collect { target ->
                scrimVisible = target != SheetValue.Hidden
            }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
                if (inputStream != null) {
                    // 限制解码尺寸, 避免相机大图(4000x3000)全尺寸解码拖慢弹窗
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(inputStream, null, bounds)
                    inputStream.close()
                    val options = BitmapFactory.Options().apply {
                        // 缩放到最长边不超过 512, 通知小图标根本用不到更高分辨率
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 512 || bounds.outHeight / (sample * 2) >= 512) {
                            sample *= 2
                        }
                        inSampleSize = sample
                    }
                    val stream2 = context.contentResolver.openInputStream(uri)
                    pendingImageBitmap = stream2?.let { BitmapFactory.decodeStream(it, null, options) }
                    stream2?.close()
                }
            } catch (e: Exception) {
                Toast.makeText(context, context.getString(R.string.load_image_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 16.dp)
                            .height(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Start
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                stringResource(R.string.search_apps),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            stringResource(R.string.system_apps),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = showSystemApps,
                            onCheckedChange = { showSystemApps = it },
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (allApps == null) {
                // 加载中: 显示转圈
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                items(filteredApps, key = { it.AppPkg }) { app ->
                    AppListItem(app, iconCache) {
                        selectedApp = app
                        showSheet = true
                        scrimVisible = true
                    }
                    Divider(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }

            ExtendedFloatingActionButton(
                onClick = { },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Text(pluralStringResource(R.plurals.app_count, filteredApps.size, filteredApps.size))
            }
            }
        }

    }

    // 全屏遮罩: 盖到状态栏 + 内容区, 与 sheet 动画同步(都由 scrimVisible 驱动)。
    // 禁用 ModalBottomSheet 自带 scrim, 避免与全屏遮罩双重变暗。
    // 拖拽能力由原生 ModalBottomSheet 保留。
    AnimatedVisibility(
        visible = scrimVisible,
        enter = fadeIn(animationSpec = tween(300)),
        exit = fadeOut(animationSpec = tween(300))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    dismissSheet()
                }
        )
    }
    if (showSheet && selectedApp != null) {
        ModalBottomSheet(
            onDismissRequest = { dismissSheet() },
            sheetState = sheetState,
            // 自带 scrim 盖不到状态栏, 且会与全屏遮罩双重变暗, 故禁用
            scrimColor = Color.Transparent,
            // 忽略系统栏 insets: 让弹窗延伸到底部导航栏区域, 手势条与弹窗背景一致,
            // 而不是露出被压暗的遮罩背景
            windowInsets = WindowInsets(0, 0, 0, 0),
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            // 内容避开导航手势条, 保证底部控件不被遮挡
            Box(Modifier.fillMaxWidth().navigationBarsPadding()) {
                AppDetailContent(
                    app = selectedApp!!,
                    pendingBitmap = pendingImageBitmap,
                    onPickImage = {
                        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        imagePickerLauncher.launch(request)
                    },
                    onSaveSuccess = {
                        refreshKey++
                        dismissSheet()
                    }
                )
            }
        }
    }
    }
}

@Composable
fun AppListItem(app: AppInfo4View, iconCache: LruCache<String, Bitmap>, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 列表项始终显示原生应用图标; 定制/库图标只作用于通知栏小图标, 在详情弹窗内预览
        // 从 LruCache 取已缩放的图标, 避免滚动时反复解码 Drawable
        val iconBitmap = remember(app.AppPkg) {
            iconCache.get(app.AppPkg) ?: app.AppIcon.toBitmap(132, 132).also {
                iconCache.put(app.AppPkg, it)
            }
        }.asImageBitmap()
        
        Image(
            bitmap = iconBitmap,
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
        )
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(text = app.AppName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = app.AppPkg, 
                style = MaterialTheme.typography.bodySmall, 
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        
        val hasCustomIcon = app.customIcon != null || app.customIconColor != null
        if (hasCustomIcon) {
            SuggestionChip(
                onClick = { },
                label = { Text(if (app.customIcon != null) stringResource(R.string.customized) else stringResource(R.string.recolored)) },
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            )
        } else if (app.libIcon != null) {
            SuggestionChip(
                onClick = { },
                label = { Text(stringResource(R.string.icon_func_lib)) },
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                )
            )
        } else if (app.noAutoFix) {
            SuggestionChip(
                onClick = { },
                label = { Text(stringResource(R.string.no_processing)) },
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailContent(
    app: AppInfo4View, 
    pendingBitmap: Bitmap?,
    onPickImage: () -> Unit,
    onSaveSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    
    // 处理模式单选: 0=无, 1=灰度, 2=反色灰度
    var iconMode by remember { mutableStateOf(0) }
    var isRounded by remember { mutableStateOf(false) }
    // 缩放/偏移: 100% = 默认(原尺寸不缩放), 0 偏移 = 居中
    var scalePercent by remember { mutableStateOf(100f) }
    var offsetX by remember { mutableStateOf(0) }
    var offsetY by remember { mutableStateOf(0) }
    
    val existingBean = remember(app.AppPkg) { CustomIconDao.getCustomIcons(context, app.AppPkg) }
    // 统一存储不带 # 的 hex, 显示和编辑更友好; 保存时再补 #
    var customHexColor by remember {
        mutableStateOf((existingBean?.iconColor ?: app.libIconColor ?: "").replace("#", ""))
    }
    // 算法处理: 默认开启, 关闭后记录 noAutoFix=true, 该应用不再做自动灰度处理
    var autoFixEnabled by remember(app.AppPkg) { mutableStateOf(existingBean?.noAutoFix != true) }

    val processedBitmap = remember(pendingBitmap, iconMode, isRounded, scalePercent, offsetX, offsetY) {
        var bmp = pendingBitmap ?: return@remember null
        when (iconMode) {
            1 -> { // 灰度
                bmp = ImageTools.getSinglePic4Pre(bmp)
            }
            2 -> { // 反色灰度 (原逻辑: 直接反色)
                bmp = ImageTools.reverseColor(bmp)
            }
        }
        if (isRounded) bmp = ImageTools.toRoundCorner(bmp, bmp.width / 2)
        // 缩放/偏移 (100% = 原尺寸不缩放)
        bmp = ImageTools.placeIcon(bmp, scalePercent, offsetX, offsetY)
        bmp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp)
            .verticalScroll(scrollState)
    ) {
        Text(text = app.AppName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(text = app.AppPkg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        
        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.auto_fix_label),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.auto_fix_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = autoFixEnabled,
                onCheckedChange = { autoFixEnabled = it }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(text = stringResource(R.string.icon_custom), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            // 预览背景用当前选中的图标背景颜色
            val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
            val previewBgColor = try {
                if (customHexColor.isNotBlank()) Color(android.graphics.Color.parseColor("#${customHexColor.trim()}"))
                else surfaceVariantColor
            } catch (e: Exception) {
                surfaceVariantColor
            }
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(previewBgColor, MaterialTheme.shapes.medium)
                    .clickable { onPickImage() },
                contentAlignment = Alignment.Center
            ) {
                val previewBitmap = processedBitmap ?: app.customIcon ?: app.libIcon
                if (previewBitmap != null) {
                    // remember 缓存 ImageBitmap, 避免拖拽弹窗时反复重建
                    val previewImage = remember(previewBitmap) { previewBitmap.asImageBitmap() }
                    Image(bitmap = previewImage, contentDescription = null, modifier = Modifier.size(60.dp), filterQuality = FilterQuality.High)
                } else {
                    Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Button(onClick = onPickImage) { Text(stringResource(R.string.change_image)) }
                if (app.customIcon != null || app.customIconColor != null || app.libIcon != null || app.noAutoFix) {
                    TextButton(onClick = {
                        // 只要存在自定义配置(图/色/关闭算法处理)就删除自定义条目
                        if (app.customIcon != null || app.customIconColor != null || app.noAutoFix) CustomIconDao.delete(context, app.AppPkg)
                        if (app.libIcon != null) IconLibDao.delete(context, app.AppPkg)
                        onSaveSuccess()
                    }) { Text(stringResource(R.string.remove_custom), color = MaterialTheme.colorScheme.error) }
                }
            }
        }

        if (pendingBitmap != null) {
            Spacer(modifier = Modifier.height(16.dp))
            // 单选: 两个模式互斥, 再次点击可取消
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = iconMode == 1, onClick = { iconMode = if (iconMode == 1) 0 else 1 }, label = { Text(stringResource(R.string.grayscale)) })
                FilterChip(selected = iconMode == 2, onClick = { iconMode = if (iconMode == 2) 0 else 2 }, label = { Text(stringResource(R.string.invert_grayscale)) })
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isRounded, onCheckedChange = { isRounded = it })
                Text(stringResource(R.string.rounded))
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.icon_position), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(4.dp))
            LabeledSlider(
                label = stringResource(R.string.icon_scale),
                value = scalePercent,
                valueRange = 40f..160f,
                displayValue = "${scalePercent.toInt()}%",
                onValueChange = { scalePercent = it }
            )
            LabeledSlider(
                label = stringResource(R.string.icon_offset_x),
                value = offsetX.toFloat(),
                valueRange = -20f..20f,
                displayValue = offsetX.toString(),
                onValueChange = { offsetX = it.roundToInt() }
            )
            LabeledSlider(
                label = stringResource(R.string.icon_offset_y),
                value = offsetY.toFloat(),
                valueRange = -20f..20f,
                displayValue = offsetY.toString(),
                onValueChange = { offsetY = it.roundToInt() }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(text = stringResource(R.string.icon_bg_color), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val presetColors = listOf(
                "#f40009", "#ff5722", "#ff9800", "#ffeb3b", "#4caf50",
                "#009688", "#2196f3", "#3f51b5", "#9c27b0", "#ffffff"
            )
            presetColors.forEach { hex ->
                val isSelected = customHexColor.replace("#", "").equals(hex.replace("#", ""), ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(android.graphics.Color.parseColor(hex)))
                        .then(
                            if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier
                        )
                        .clickable { customHexColor = hex.replace("#", "") },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = if (isColorDark(hex)) Color.White else Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = customHexColor,
            onValueChange = { customHexColor = it.replace("#", "") },
            label = { Text(stringResource(R.string.hex_input_label)) },
            placeholder = { Text("f40009") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = {
                val bean = CustomIconDao.getCustomIcons(context, app.AppPkg) ?: CustomIconBean().apply {
                    this.pkgName = app.AppPkg
                    this.label = app.AppName
                }
                // 保存时补回 # 前缀, 供 hooker 的 Color.parseColor 解析
                bean.iconColor = if (customHexColor.isBlank()) "" else "#${customHexColor.trim()}"
                bean.noAutoFix = !autoFixEnabled
                if (processedBitmap != null) {
                    // processedBitmap 已包含标准化/灰度/反色/圆角等全部处理效果
                    bean.iconBase64 = ImageTools.bitmapToBase64(processedBitmap)
                }
                // 没有任何实际配置(无图标/无颜色/算法处理开启/无隐藏配置)时删除条目, 保持默认状态
                val hasIcon = !bean.iconBase64.isNullOrEmpty()
                val hasColor = !bean.iconColor.isNullOrEmpty()
                val hasHidden = bean.noHandle || bean.expandHeadsUp || bean.expandStatusBar
                if (!hasIcon && !hasColor && !bean.noAutoFix && !hasHidden) {
                    if (existingBean != null) CustomIconDao.delete(context, app.AppPkg)
                } else {
                    CustomIconDao.save(context, bean)
                }
                onSaveSuccess()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large
        ) {
            Text(stringResource(R.string.save_confirm))
        }
    }
}

/**
 * 带标签和当前值的滑块
 */
@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(56.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f)
        )
        Text(displayValue, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
    }
}

/**
 * 判断 hex 颜色是否为深色, 用于选中色块上勾选图标的对比色
 */
private fun isColorDark(hex: String): Boolean {
    return try {
        val color = Color(android.graphics.Color.parseColor(hex))
        val luminance = (0.299 * color.red + 0.587 * color.green + 0.114 * color.blue)
        luminance < 0.5
    } catch (e: Exception) {
        false
    }
}
