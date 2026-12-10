package com.miplata.kotlin.foto

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File

/* 📸 HEIF → JPG: el Samsung saca las fotos en HEIF (alta eficiencia) y a veces el lector de texto no las entiende.
   Esto abre cualquier foto (HEIF, HEIC, JPG, PNG, WEBP), la endereza y la guarda como JPG.
   Llamar fuera del hilo principal. */
object ConvertirJpg {
    private const val LADO_MAX = 3200

    /** Abre la foto como imagen común, achicada si es enorme, ya derecha. */
    fun abrir(ctx: Context, uri: Uri, ladoMax: Int = LADO_MAX): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            val fuente = ImageDecoder.createSource(ctx.contentResolver, uri)
            return ImageDecoder.decodeBitmap(fuente) { dec, info, _ ->
                val (w, h) = info.size.width to info.size.height
                val lado = maxOf(w, h)
                if (lado > ladoMax) { val f = ladoMax.toFloat() / lado; dec.setTargetSize((w * f).toInt(), (h * f).toInt()) }
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE        // para poder guardarla y pasársela al lector
            }   // ImageDecoder ya respeta el giro de la foto
        }
        val cr = ctx.contentResolver
        val tam = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, tam) }
        var escala = 1
        while (maxOf(tam.outWidth, tam.outHeight) / escala > ladoMax) escala *= 2
        val bmp = cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = escala }) }
            ?: throw IllegalStateException("Este teléfono no puede abrir ese formato de foto")
        val giro = runCatching { cr.openInputStream(uri)!!.use { androidx.exifinterface.media.ExifInterface(it).rotationDegrees } }.getOrDefault(0)
        if (giro == 0) return bmp
        val m = android.graphics.Matrix().apply { postRotate(giro.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /** Guarda la foto como JPG en un archivo (por ejemplo, adentro de la app). */
    fun aArchivo(ctx: Context, uri: Uri, destino: File, calidad: Int = 92): File {
        val bmp = abrir(ctx, uri)
        destino.parentFile?.mkdirs()
        destino.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, calidad, it) }
        return destino
    }

    /** Convierte y guarda en la galería, en la carpeta Imágenes/Mi plata. Devuelve el nombre del archivo nuevo. */
    fun aGaleria(ctx: Context, uri: Uri, calidad: Int = 95): String {
        val bmp = abrir(ctx, uri, ladoMax = 8000)
        val nombre = nombreJpg(ctx, uri)
        val cr = ctx.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val datos = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, nombre)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Mi plata")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val nuevo = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, datos) ?: throw IllegalStateException("No pude crear el archivo en la galería")
            try {
                cr.openOutputStream(nuevo)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, calidad, it) }
                cr.update(nuevo, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) { cr.delete(nuevo, null, null); throw e }
        } else {
            val dir = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "Mi plata").apply { mkdirs() }
            File(dir, nombre).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, calidad, it) }
        }
        return nombre
    }

    private fun nombreJpg(ctx: Context, uri: Uri): String {
        val original = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val base = original?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "foto_${System.currentTimeMillis()}"
        return "$base.jpg"
    }
}
