package io.github.daioooor36.tripbook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.UUID

/** 여행 썸네일을 앱 내부 저장소(files/covers/)에 줄여서 저장한다. 원본 사진 권한이 사라져도 계속 보인다. */
object CoverStore {
    private const val MAX_SIDE = 1280

    private fun dir(context: Context) = File(context.filesDir, "covers").apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    /** 사진을 읽어 긴 변 1280px JPEG로 저장하고 파일 이름을 돌려준다 (IO 스레드에서 호출) */
    fun save(context: Context, uri: Uri): String {
        val bitmap = decode(context, uri)
        val name = "cover_${UUID.randomUUID()}.jpg"
        file(context, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bitmap.recycle()
        return name
    }

    fun delete(context: Context, name: String?) {
        if (name.isNullOrBlank() || name.contains('/')) return
        file(context, name).delete()
    }

    fun load(context: Context, name: String): Bitmap? =
        file(context, name).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    private fun decode(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder는 사진의 회전(EXIF) 정보도 반영한다
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = minOf(1.0, MAX_SIDE.toDouble() / maxOf(w, h))
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("사진을 열 수 없어요")
    }
}
