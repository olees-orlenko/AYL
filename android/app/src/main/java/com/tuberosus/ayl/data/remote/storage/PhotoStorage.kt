package com.tuberosus.ayl.data.remote.storage

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal suspend fun uploadResizedJpeg(context: Context, uri: Uri, path: String): String {
    val request = ImageRequest.Builder(context)
        .data(uri)
        .size(1600)
        .scale(Scale.FIT)
        .precision(Precision.EXACT)
        .allowHardware(false)
        .build()
    val image = when (val result = context.imageLoader.execute(request)) {
        is SuccessResult -> result.image
        is ErrorResult -> throw result.throwable
    }
    val jpeg = withContext(Dispatchers.Default) {
        ByteArrayOutputStream().use { bytes ->
            check(image.toBitmap().compress(Bitmap.CompressFormat.JPEG, 82, bytes))
            bytes.toByteArray()
        }
    }
    require(jpeg.size <= 5 * 1024 * 1024)
    return uploadJpegBytes(jpeg, path)
}

internal suspend fun uploadJpegBytes(jpeg: ByteArray, path: String): String {
    val ref = FirebaseStorage.getInstance().reference.child(path)
    ref.putBytes(jpeg, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
    return ref.downloadUrl.await().toString()
}
