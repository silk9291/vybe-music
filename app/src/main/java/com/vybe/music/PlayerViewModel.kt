package com.vybe.music

import android.app.Application
import android.content.ComponentName
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

private val android.content.Context.store by preferencesDataStore("vybe")
private val LIKED = stringSetPreferencesKey("liked")

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    var player by mutableStateOf<MediaController?>(null); private set
    var tracks by mutableStateOf(demoTracks); private set
    var liked by mutableStateOf(emptySet<String>()); private set
    var currentId by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableStateOf(Player.REPEAT_MODE_OFF); private set
    var speed by mutableStateOf(1f); private set
    var position by mutableStateOf(0L); private set
    var duration by mutableStateOf(0L); private set
    var error by mutableStateOf<String?>(null); private set

    private val future = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java))
    ).buildAsync()

    init {
        future.addListener({ player = future.get() }, ContextCompat.getMainExecutor(app))
        viewModelScope.launch { app.store.data.collect { liked = it[LIKED] ?: emptySet() } }
        viewModelScope.launch {
            while (isActive) {
                player?.let {
                    currentId = it.currentMediaItem?.mediaId
                    playing = it.isPlaying
                    shuffle = it.shuffleModeEnabled
                    repeat = it.repeatMode
                    speed = it.playbackParameters.speed
                    position = it.currentPosition
                    duration = it.duration.coerceAtLeast(0)
                    error = it.playerError?.let { "Couldn't play this track. Check your connection and tap it again." }
                }
                delay(300)
            }
        }
    }

    fun play(list: List<Track>, index: Int): Unit? = player?.run {
        setMediaItems(list.map {
            MediaItem.Builder().setMediaId(it.id)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(it.url)).build())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build())
                .build()
        }, index, 0L)
        prepare(); play()
    }

    fun toggle(): Unit? = player?.run { if (isPlaying) pause() else { prepare(); play() } }
    fun next() = player?.seekToNext()
    fun previous() = player?.seekToPrevious()
    fun seek(ms: Long) = player?.seekTo(ms)
    fun toggleShuffle() = player?.run { shuffleModeEnabled = !shuffleModeEnabled }
    fun cycleRepeat() = player?.run { repeatMode = (repeatMode + 1) % 3 }
    fun cycleSpeed() = player?.run { setPlaybackSpeed(if (speed >= 2f) 0.75f else speed + 0.25f) }

    fun like(id: String) = viewModelScope.launch {
        getApplication<Application>().store.edit {
            val old = it[LIKED] ?: emptySet()
            it[LIKED] = if (id in old) old - id else old + id
        }
    }

    fun loadLocal() = viewModelScope.launch {
        val local = withContext(Dispatchers.IO) {
            val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val out = mutableListOf<Track>()
            getApplication<Application>().contentResolver.query(
                base, arrayOf("_id", "title", "artist"), "is_music != 0", null, "title"
            )?.use {
                while (it.moveToNext()) {
                    val id = it.getLong(0)
                    out += Track("local$id", it.getString(1) ?: "Untitled", it.getString(2) ?: "Unknown artist",
                        ContentUris.withAppendedId(base, id).toString())
                }
            }
            out
        }
        tracks = demoTracks + local
    }

    override fun onCleared() = MediaController.releaseFuture(future)
}
