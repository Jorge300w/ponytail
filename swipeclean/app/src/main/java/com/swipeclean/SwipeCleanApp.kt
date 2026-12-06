package com.swipeclean

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder
import com.swipeclean.data.AppDatabase

class SwipeCleanApp : Application(), SingletonImageLoader.Factory {
    val db by lazy { AppDatabase.create(this) }

    // Coil necesita el decodificador de video para mostrar miniaturas de videos.
    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components { add(VideoFrameDecoder.Factory()) }
        .build()
}
