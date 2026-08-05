package com.ethan.noticefix.activity

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ethan.noticefix.R
import com.ethan.noticefix.dao.CustomIconDao
import com.ethan.noticefix.dao.IconLibDao
import com.ethan.noticefix.ui.theme.NoticeFixTheme
import com.ethan.noticefix.utils.AppNotification
import com.ethan.noticefix.utils.CommandUtil
import com.ethan.noticefix.utils.TaskUtils
import com.google.gson.Gson
import java.io.InputStream
import java.nio.charset.StandardCharsets

open class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        
        setContent {
            NoticeFixTheme {
                MainScreen(
                    xposedActive = isModuleActive(),
                    onImportClick = { importLauncher.launch(Intent(Intent.ACTION_GET_CONTENT).apply { type = "application/json" }) },
                    onExportClick = { exportLauncher.launch("noticefix_custom_icons.json") },
                    onManageClick = { startActivity(Intent(this, AppListActivity::class.java)) },
                    onResetNotice = { handleResetNotice() },
                    onRestartSystemUI = { CommandUtil.restartSystemUI(this) }
                )
            }
        }
    }

    /**
     * 此方法由 Xposed 模块 Hook 并返回 true 以证明模块已激活
     */
    open fun isModuleActive(): Boolean {
        return false
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                val stream: InputStream? = contentResolver.openInputStream(uri)
                if (stream != null) IconLibDao.readAndInitIconLib(this, stream)
            }
        }
    }

    /**
     * 将各 App 的自定义图标配置导出为 JSON 文件
     */
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        TaskUtils.createTask {
            try {
                val allIcons = CustomIconDao.getAllCustomIcons(this).values.toList()
                val json = Gson().toJson(allIcons)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(StandardCharsets.UTF_8))
                }
                runOnUiThread {
                    Toast.makeText(this, getString(R.string.export_success), Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    Toast.makeText(this, getString(R.string.export_fail), Toast.LENGTH_SHORT).show()
                }
            }
            null
        }
    }

    private fun handleResetNotice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        AppNotification.sendFlashNoticeMessage(this, null)
        Toast.makeText(this, getString(R.string.reset_sent), Toast.LENGTH_SHORT).show()
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) AppNotification.sendFlashNoticeMessage(this, null)
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    xposedActive: Boolean,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onManageClick: () -> Unit,
    onResetNotice: () -> Unit,
    onRestartSystemUI: () -> Unit
) {
    var showRestartConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Black) })
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                StatusBadge(xposedActive)
            }

            item {
                ActionCard(
                    title = stringResource(R.string.menu_manage_title),
                    desc = stringResource(R.string.menu_manage_desc),
                    icon = Icons.Default.List,
                    onClick = onManageClick,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            }

            item {
                ActionCard(
                    title = stringResource(R.string.menu_import_title),
                    desc = stringResource(R.string.menu_import_desc),
                    icon = ImageVector.vectorResource(R.drawable.ic_import),
                    onClick = onImportClick,
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            }

            item {
                ActionCard(
                    title = stringResource(R.string.menu_export_title),
                    desc = stringResource(R.string.menu_export_desc),
                    icon = ImageVector.vectorResource(R.drawable.ic_export),
                    onClick = onExportClick,
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            }

            item {
                ActionCard(
                    title = stringResource(R.string.menu_reset_title),
                    desc = stringResource(R.string.menu_reset_desc),
                    icon = Icons.Default.Refresh,
                    onClick = onResetNotice,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                )
            }

            item {
                OutlinedButton(
                    onClick = { showRestartConfirm = true },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Build, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.restart_systemui))
                }
            }
        }
    }

    if (showRestartConfirm) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            title = { Text(stringResource(R.string.confirm)) },
            text = { Text(stringResource(R.string.restart_systemui_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showRestartConfirm = false
                    onRestartSystemUI()
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showRestartConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
fun StatusBadge(active: Boolean) {
    val dark = isSystemInDarkTheme()
    val bgColor = if (active) {
        if (dark) Color(0xFF1B3A1B) else Color(0xFFE8F5E9)
    } else {
        if (dark) Color(0xFF3A1B1B) else Color(0xFFFFEBEE)
    }
    val dotColor = if (active) {
        if (dark) Color(0xFF81C784) else Color(0xFF4CAF50)
    } else {
        if (dark) Color(0xFFE57373) else Color(0xFFF44336)
    }
    val textColor = if (active) {
        if (dark) Color(0xFFA5D6A7) else Color(0xFF2E7D32)
    } else {
        if (dark) Color(0xFFEF9A9A) else Color(0xFFC62828)
    }
    Surface(
        color = bgColor,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(dotColor, CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(
                if (active) stringResource(R.string.module_active) else stringResource(R.string.module_inactive),
                style = MaterialTheme.typography.titleSmall,
                color = textColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionCard(
    title: String,
    desc: String,
    icon: ImageVector,
    onClick: () -> Unit,
    containerColor: Color,
    trailing: @Composable (() -> Unit)? = null
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(desc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.alpha(0.8f))
            }
            if (trailing != null) {
                trailing()
                Spacer(Modifier.width(16.dp))
            }
            Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
        }
    }
}