package com.example.localreels

import android.net.Uri

data class VideoItem(
    val uri: Uri,
    val name: String,
    val durationMs: Long
)
