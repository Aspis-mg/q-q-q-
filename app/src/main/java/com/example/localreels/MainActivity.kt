package com.example.localreels

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var pager: ViewPager2
    private lateinit var videoAdapter: VideoAdapter
    private var player: ExoPlayer? = null
    private var videos: List<VideoItem> = emptyList()
    private var currentPosition = 0

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) loadVideos()
            else showMessage("برای نمایش ویدیوها، اجازه دسترسی به ویدیوها را فعال کن.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        pager = ViewPager2(this).apply {
            orientation = ViewPager2.ORIENTATION_VERTICAL
            offscreenPageLimit = 1
        }
        setContentView(pager)

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                currentPosition = position
                playVideo(position)
            }
        })

        checkPermission()
    }

    private fun checkPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            loadVideos()
        } else {
            permissionLauncher.launch(permission)
        }
    }

    private fun loadVideos() {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION
        )
        val result = mutableListOf<VideoItem>()

        try {
            contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: "Video"
                    val duration = cursor.getLong(durationColumn)
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(VideoItem(uri, name, duration))
                }
            }
        } catch (_: Exception) {
            showMessage("خواندن ویدیوها با مشکل روبه‌رو شد.")
        }

        videos = result
        videoAdapter = VideoAdapter(videos)
        pager.adapter = videoAdapter

        if (videos.isEmpty()) {
            showMessage("ویدیویی در حافظه پیدا نکردم.")
        } else {
            currentPosition = 0
            playVideo(0)
        }
    }

    private fun playVideo(position: Int) {
        if (videos.isEmpty() || position !in videos.indices) return

        val exoPlayer = player ?: ExoPlayer.Builder(this).build().also { player = it }
        exoPlayer.setMediaItem(MediaItem.fromUri(videos[position].uri))
        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        pager.post {
            val recyclerView = pager.getChildAt(0) as? RecyclerView ?: return@post
            for (index in 0 until recyclerView.childCount) {
                val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(index))
                if (holder is VideoAdapter.VideoHolder) holder.attachPlayer(null)
            }
            val holder = recyclerView.findViewHolderForAdapterPosition(position)
            if (holder is VideoAdapter.VideoHolder) holder.attachPlayer(exoPlayer)
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onResume() {
        super.onResume()
        if (videos.isNotEmpty()) player?.play()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun formatDuration(milliseconds: Long): String {
        val seconds = TimeUnit.MILLISECONDS.toSeconds(milliseconds)
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
    }

    inner class VideoAdapter(private val items: List<VideoItem>) :
        RecyclerView.Adapter<VideoAdapter.VideoHolder>() {

        inner class VideoHolder(private val root: FrameLayout) : RecyclerView.ViewHolder(root) {
            private val playerView = PlayerView(this@MainActivity).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            private val fileName = TextView(this@MainActivity).apply {
                setTextColor(android.graphics.Color.WHITE)
                textSize = 14f
                setPadding(16, 10, 16, 10)
                setBackgroundColor(0x66000000)
            }

            private val duration = TextView(this@MainActivity).apply {
                setTextColor(android.graphics.Color.WHITE)
                textSize = 12f
                setPadding(16, 6, 16, 6)
                setBackgroundColor(0x55000000)
            }

            init {
                root.setBackgroundColor(android.graphics.Color.BLACK)
                root.addView(playerView)

                val details = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(fileName)
                    addView(duration)
                }

                val params = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    setMargins(14, 14, 14, 36)
                }
                root.addView(details, params)

                root.setOnClickListener {
                    val activePlayer = player ?: return@setOnClickListener
                    if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                }
            }

            fun bind(item: VideoItem) {
                fileName.text = item.name
                duration.text = formatDuration(item.durationMs)
                playerView.player = null
            }

            fun attachPlayer(activePlayer: Player?) {
                playerView.player = activePlayer
            }
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): VideoHolder {
            return VideoHolder(FrameLayout(this@MainActivity))
        }

        override fun onBindViewHolder(holder: VideoHolder, position: Int) {
            holder.bind(items[position])
            if (position == currentPosition) holder.attachPlayer(player)
        }

        override fun getItemCount(): Int = items.size

        override fun onViewRecycled(holder: VideoHolder) {
            holder.attachPlayer(null)
            super.onViewRecycled(holder)
        }
    }
}
