package com.example

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    MainScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appSettings = remember { AppSettings(context) }

    // Settings States
    var isEnabled by remember { mutableStateOf(appSettings.isEnabled) }
    var isQuietHoursEnabled by remember { mutableStateOf(appSettings.isQuietHoursEnabled) }
    var quietHoursStart by remember { mutableStateOf(appSettings.quietHoursStart) }
    var quietHoursEnd by remember { mutableStateOf(appSettings.quietHoursEnd) }
    var isWakeupReminderEnabled by remember { mutableStateOf(appSettings.isWakeupReminderEnabled) }
    var isBedtimeReminderEnabled by remember { mutableStateOf(appSettings.isBedtimeReminderEnabled) }
    var customMp3Uri by remember { mutableStateOf(appSettings.customMp3Uri) }
    var customMp3Name by remember { mutableStateOf(appSettings.customMp3Name) }
    var volumeTts by remember { mutableStateOf(appSettings.volumeTts) }
    var volumeChime by remember { mutableStateOf(appSettings.volumeChime) }

    // Media states
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlayingPreview by remember { mutableStateOf(false) }
    var isSpeakingPreview by remember { mutableStateOf(false) }

    // Permission states
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var hasExactAlarmPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                alarmManager?.canScheduleExactAlarms() ?: true
            } else {
                true
            }
        )
    }

    LaunchedEffect(Unit) {
        while (true) {
            hasExactAlarmPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                alarmManager?.canScheduleExactAlarms() ?: true
            } else {
                true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasNotificationPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }
            delay(2000)
        }
    }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            Toast.makeText(context, "Đã cấp quyền thông báo thành công!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Hãy cấp quyền thông báo để chuông báo hoạt động ổn định nhất!", Toast.LENGTH_LONG).show()
        }
    }

    // Storage access document picker launcher
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                // Request persistable permission
                val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)

                val fileName = getFileName(context, uri)
                appSettings.customMp3Uri = uri.toString()
                appSettings.customMp3Name = fileName
                customMp3Uri = uri.toString()
                customMp3Name = fileName
                Toast.makeText(context, "Đã chọn nhạc chuông: $fileName", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("MainActivity", "Failed to take persistable URI permission", e)
                Toast.makeText(context, "Lỗi lấy quyền đọc tệp âm thanh!", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Release player on dispose
    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    // Dynamic badge state updater
    var currentBadgeText by remember { mutableStateOf("") }
    var currentBadgeColor by remember { mutableStateOf(Color.Gray) }

    LaunchedEffect(isEnabled, isQuietHoursEnabled, quietHoursStart, quietHoursEnd) {
        while (true) {
            val calendar = Calendar.getInstance()
            val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
            val isQuietTime = isQuietHoursEnabled && HourlyAlarmReceiver.isHourInQuietTime(
                currentHour, quietHoursStart, quietHoursEnd
            )

            if (!isEnabled) {
                currentBadgeText = "Đang Tắt ❌"
                currentBadgeColor = Color(0xFFD32F2F)
            } else if (isQuietTime) {
                currentBadgeText = "Giờ Yên Lặng 🤫 (Mute)"
                currentBadgeColor = Color(0xFFF57C00)
            } else {
                currentBadgeText = "Đang Hoạt Động 🔔"
                currentBadgeColor = Color(0xFF388E3C)
            }
            delay(5000)
        }
    }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        // App Header
        CenterAlignedTopAppBar(
            title = {
                Text(
                    "Đọc Giờ Tự Động",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero banner image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.clock_banner),
                    contentDescription = "Clock banner background",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Current Digital Clock
                    DigitalClock()
                    
                    // Status Badge
                    Surface(
                        color = currentBadgeColor,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = currentBadgeText,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Notification Permission Card (For Android 13+)
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = "Cảnh báo",
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                "Yêu cầu quyền thông báo",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Ứng dụng cần quyền này để hiển thị thông báo trạng thái và kích hoạt giờ đọc chuẩn xác hàng giờ.",
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Cấp Quyền Ngay")
                        }
                    }
                }
            }

            // Exact Alarm Permission Card (For Android 12+)
            if (!hasExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = "Cảnh báo",
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                "Quyền Báo động chính xác",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Android yêu cầu quyền Báo động chính xác để đọc giờ đúng giây đúng phút chuẩn xác 100% hàng giờ.",
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    try {
                                        val intent = Intent(Settings.ACTION_SETTINGS)
                                        context.startActivity(intent)
                                    } catch (ex: Exception) {
                                        Toast.makeText(context, "Không thể mở cài đặt hệ thống!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Cấp Quyền Báo Thức")
                        }
                    }
                }
            }

            // Primary Toggle Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Kích Hoạt Đọc Giờ",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            if (isEnabled) "Tự động phát giọng nói thông báo giờ mỗi khi bước sang giờ mới" else "Tính năng đọc giờ đang tạm tắt",
                            fontSize = 13.sp,
                            color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                            isEnabled = checked
                            appSettings.isEnabled = checked
                            if (checked) {
                                AlarmScheduler.scheduleNextAlarm(context)
                                Toast.makeText(context, "Đã bật đọc giờ tự động!", Toast.LENGTH_SHORT).show()
                            } else {
                                AlarmScheduler.cancelAlarm(context)
                                Toast.makeText(context, "Đã tắt đọc giờ tự động!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // Custom MP3 Audio Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = "Chime icon", tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Nhạc Chuông MP3 Cá Nhân",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Bạn có thể chọn một file MP3 để phát làm âm báo chime trước khi giọng nói tự nhiên đọc giờ.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // File picker panel
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Nhạc chuông hiện tại:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = customMp3Name.ifEmpty { "Mặc định (Chime System)" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Choose File Button
                                Button(
                                    onClick = {
                                        try {
                                            audioPickerLauncher.launch(arrayOf("audio/*"))
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Thiết bị không hỗ trợ bộ chọn tệp này!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = "Open file")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Chọn File MP3")
                                }

                                // Clear Button if exists
                                if (customMp3Uri.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            appSettings.customMp3Uri = ""
                                            appSettings.customMp3Name = ""
                                            customMp3Uri = ""
                                            customMp3Name = ""
                                            stopChimePreview(mediaPlayer) {
                                                mediaPlayer = null
                                                isPlayingPreview = false
                                            }
                                            Toast.makeText(context, "Đã khôi phục nhạc chuông mặc định", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Xóa nhạc chuông")
                                    }
                                }
                            }
                        }
                    }

                    if (customMp3Uri.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        // Chime Volume Slider
                        Text(
                            text = "Âm lượng Nhạc Chuông: ${(volumeChime * 100).toInt()}%",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = volumeChime,
                            onValueChange = {
                                volumeChime = it
                                appSettings.volumeChime = it
                            },
                            valueRange = 0f..1f
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        // Play Chime Preview Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (!isPlayingPreview) {
                                TextButton(
                                    onClick = {
                                        playChimePreview(
                                            context = context,
                                            uriString = customMp3Uri,
                                            volume = volumeChime,
                                            onStarted = { player ->
                                                mediaPlayer = player
                                                isPlayingPreview = true
                                            },
                                            onCompleted = {
                                                mediaPlayer = null
                                                isPlayingPreview = false
                                            }
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play icon")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Nghe Thử Nhạc Chuông")
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        stopChimePreview(mediaPlayer) {
                                            mediaPlayer = null
                                            isPlayingPreview = false
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = "Stop icon")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Dừng Phát")
                                }
                            }
                        }
                    }
                }
            }

            // Voice Speech Settings Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Voice icon", tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Cài Đặt Giọng Nói",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    // TTS Volume Slider
                    Text(
                        text = "Âm lượng Giọng Đọc: ${(volumeTts * 100).toInt()}%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = volumeTts,
                        onValueChange = {
                            volumeTts = it
                            appSettings.volumeTts = it
                        },
                        valueRange = 0f..1f
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Test Voice announcement button
                    Button(
                        onClick = {
                            if (!isSpeakingPreview) {
                                isSpeakingPreview = true
                                val calendar = Calendar.getInstance()
                                val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
                                val previewText = "Bây giờ là $currentHour giờ."
                                
                                speakVoicePreview(
                                    context = context,
                                    text = previewText,
                                    volumeTts = volumeTts,
                                    customMp3Uri = customMp3Uri,
                                    volumeChime = volumeChime,
                                    onFinished = {
                                        isSpeakingPreview = false
                                    }
                                )
                            }
                        },
                        enabled = !isSpeakingPreview,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSpeakingPreview) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang thử giọng đọc...")
                        } else {
                            Icon(Icons.Default.Campaign, contentDescription = "Test speak")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thử Giọng Nói Và Chuông Báo")
                        }
                    }
                }
            }

            // Quiet Hours Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Snooze, contentDescription = "Quiet hours icon", tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Thời Gian Yên Lặng (DND)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Switch(
                            checked = isQuietHoursEnabled,
                            onCheckedChange = { checked ->
                                isQuietHoursEnabled = checked
                                appSettings.isQuietHoursEnabled = checked
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Ngắt âm báo đọc giờ hàng giờ trong một khoảng thời gian cố định để tránh làm phiền khi bạn ngủ.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isQuietHoursEnabled) {
                        Spacer(modifier = Modifier.height(16.dp))

                        // Start Hour Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Bắt đầu im lặng:",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${quietHoursStart}h00 tối (Đêm)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = quietHoursStart.toFloat(),
                            onValueChange = {
                                val valueInt = it.toInt()
                                quietHoursStart = valueInt
                                appSettings.quietHoursStart = valueInt
                            },
                            valueRange = 0f..23f,
                            steps = 22
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // End Hour Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Kết thúc im lặng:",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${quietHoursEnd}h00 sáng",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = quietHoursEnd.toFloat(),
                            onValueChange = {
                                val valueInt = it.toInt()
                                quietHoursEnd = valueInt
                                appSettings.quietHoursEnd = valueInt
                            },
                            valueRange = 0f..23f,
                            steps = 22
                        )
                    }
                }
            }

            // Special Reminders Card (Wakeup & Bedtime)
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Alarm, contentDescription = "Reminder icon", tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Nhắc Nhở Đặc Biệt (Anh Mậu)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    // Bedtime Reminder Toggle
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Nhắc nhở giờ đi ngủ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Switch(
                                checked = isBedtimeReminderEnabled,
                                onCheckedChange = { checked ->
                                    isBedtimeReminderEnabled = checked
                                    appSettings.isBedtimeReminderEnabled = checked
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Đúng ${quietHoursStart}h00 đêm ứng dụng im lặng sẽ nhắc nhở:\n\"Bây giờ là ${quietHoursStart} giờ đêm đã khuya rồi đi ngủ thôi anh Mậu ơi.\"",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val text = "Bây giờ là ${quietHoursStart} giờ đêm đã khuya rồi đi ngủ thôi anh Mậu ơi."
                                speakVoicePreview(context, text, volumeTts, customMp3Uri, volumeChime) {}
                            },
                            modifier = Modifier.align(Alignment.End),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("Nghe Thử Lời Nhắc", fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Wakeup Reminder Toggle
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Nhắc nhở giờ thức dậy",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Switch(
                                checked = isWakeupReminderEnabled,
                                onCheckedChange = { checked ->
                                    isWakeupReminderEnabled = checked
                                    appSettings.isWakeupReminderEnabled = checked
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Đúng ${quietHoursEnd}h00 sáng khi hết giờ im lặng ứng dụng sẽ nhắc nhở:\n\"Bây giờ là ${quietHoursEnd} giờ. Đã đến giờ thức dậy rồi anh Mậu ơi.\"",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val text = "Bây giờ là ${quietHoursEnd} giờ. Đã đến giờ thức dậy rồi anh Mậu ơi."
                                speakVoicePreview(context, text, volumeTts, customMp3Uri, volumeChime) {}
                            },
                            modifier = Modifier.align(Alignment.End),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("Nghe Thử Lời Nhắc", fontSize = 11.sp)
                        }
                    }
                }
            }
            
            // Info footer
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Ứng dụng chạy ngoại tuyến, hoàn toàn không tốn dữ liệu di động, bộ nhớ và pin tối thiểu.",
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
fun DigitalClock() {
    var timeText by remember { mutableStateOf("--:--:--") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (true) {
            val calendar = Calendar.getInstance()
            val hour = calendar.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
            val minute = calendar.get(Calendar.MINUTE).toString().padStart(2, '0')
            val second = calendar.get(Calendar.SECOND).toString().padStart(2, '0')
            timeText = "$hour:$minute:$second"
            
            val day = calendar.get(Calendar.DAY_OF_MONTH)
            val month = calendar.get(Calendar.MONTH) + 1
            val year = calendar.get(Calendar.YEAR)
            dateText = "Ngày $day tháng $month năm $year"
            
            delay(1000)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        Text(
            text = timeText,
            fontSize = 42.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = dateText,
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
    }
}

// Helper: Query display name from Audio SAF Uri
fun getFileName(context: Context, uri: Uri): String {
    var name = ""
    val cursor = context.contentResolver.query(uri, null, null, null, null)
    cursor?.use {
        if (it.moveToFirst()) {
            val displayNameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (displayNameIndex != -1) {
                name = it.getString(displayNameIndex)
            }
        }
    }
    if (name.isEmpty()) {
        name = uri.lastPathSegment ?: "Custom Audio"
    }
    return name
}

// Preview playback methods
fun playChimePreview(
    context: Context,
    uriString: String,
    volume: Float,
    onStarted: (MediaPlayer) -> Unit,
    onCompleted: () -> Unit
) {
    try {
        val uri = Uri.parse(uriString)
        val mp = MediaPlayer().apply {
            setDataSource(context, uri)
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setVolume(volume, volume)
        }
        mp.setOnCompletionListener {
            mp.release()
            onCompleted()
        }
        mp.setOnErrorListener { player, what, extra ->
            Log.e("MainActivity", "Preview error $what, $extra")
            player.release()
            onCompleted()
            true
        }
        mp.prepare()
        mp.start()
        onStarted(mp)
    } catch (e: Exception) {
        Log.e("MainActivity", "Failed to start preview playing", e)
        Toast.makeText(context, "Không thể phát nhạc chuông này!", Toast.LENGTH_SHORT).show()
        onCompleted()
    }
}

fun stopChimePreview(mediaPlayer: MediaPlayer?, onStopped: () -> Unit) {
    try {
        mediaPlayer?.stop()
        mediaPlayer?.release()
    } catch (e: Exception) {
        Log.e("MainActivity", "Failed to stop preview", e)
    }
    onStopped()
}

// Speak voice preview sequence (chime if specified then speak)
fun speakVoicePreview(
    context: Context,
    text: String,
    volumeTts: Float,
    customMp3Uri: String,
    volumeChime: Float,
    onFinished: () -> Unit
) {
    fun speakTextNow() {
        val announcer = VoiceAnnouncer(context) {
            onFinished()
        }
        announcer.speak(text, volumeTts)
    }

    if (customMp3Uri.isNotEmpty()) {
        try {
            val uri = Uri.parse(customMp3Uri)
            val mp = MediaPlayer().apply {
                setDataSource(context, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setVolume(volumeChime, volumeChime)
            }
            mp.setOnCompletionListener {
                mp.release()
                speakTextNow()
            }
            mp.setOnErrorListener { player, what, extra ->
                Log.e("MainActivity", "Preview chime error $what, $extra")
                player.release()
                speakTextNow()
                true
            }
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            Log.e("MainActivity", "Preview chime start failed", e)
            speakTextNow()
        }
    } else {
        speakTextNow()
    }
}
