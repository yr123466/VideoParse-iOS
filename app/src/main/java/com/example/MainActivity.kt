package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import coil.ImageLoader
import com.example.ui.screens.MainScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.VideoParseViewModel
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shareIntent = intent
        val sharedText = if (shareIntent?.action == Intent.ACTION_SEND) {
            shareIntent.getStringExtra(Intent.EXTRA_TEXT)
        } else null

        try {
            val imageLoader = ImageLoader.Builder(this)
                .okHttpClient {
                    OkHttpClient.Builder()
                        .addInterceptor { chain ->
                            val newReq = chain.request().newBuilder()
                                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                                .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                                .build()
                            chain.proceed(newReq)
                        }
                        .build()
                }
                .crossfade(true)
                .build()
            Coil.setImageLoader(imageLoader)
        } catch (_: Exception) {
        }

        setContent {
            MyApplicationTheme {
                val viewModel: VideoParseViewModel = viewModel()
                val accepted by viewModel.isDisclaimerAccepted.collectAsStateWithLifecycle()
                var consumed by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(accepted, consumed) {
                    if (accepted && !consumed && !sharedText.isNullOrBlank()) {
                        consumed = true
                        viewModel.pasteText(sharedText)
                        viewModel.parse()
                    }
                }
                val progress by viewModel.downloadState.collectAsStateWithLifecycle()
                LaunchedEffect(progress.status) {
                    if (progress.status == com.example.data.download.DownloadStatus.DOWNLOADING &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        val prefs = getSharedPreferences("notifications", MODE_PRIVATE)
                        if (!prefs.getBoolean("asked", false)) {
                            prefs.edit().putBoolean("asked", true).apply()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainScreen(viewModel = viewModel)
                }
            }
        }
    }
}
