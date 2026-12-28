package com.magpie.android.ui.common

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.decode.SvgDecoder
import coil.fetch.SourceResult
import coil.request.ImageRequest
import coil.request.Options
import com.magpie.android.ui.theme.LocalApplePalette
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class BrandIconEndpoint(
    val managementBaseUrl: String = "",
    val cookieHeader: String = "",
)

val LocalBrandIconEndpoint = compositionLocalOf { BrandIconEndpoint() }

private object BrandIconCache {
    @Volatile
    private var assetSet: Set<String>? = null

    @Volatile
    private var loader: ImageLoader? = null

    fun assets(context: Context): Set<String> {
        return assetSet ?: synchronized(this) {
            assetSet ?: runCatching {
                context.assets.list("brand-icons")?.toSet().orEmpty()
            }.getOrDefault(emptySet()).also { assetSet = it }
        }
    }

    fun imageLoader(context: Context): ImageLoader {
        return loader ?: synchronized(this) {
            loader ?: run {
                val systemProxySelector = ProxySelector.getDefault()
                val okHttp = OkHttpClient.Builder()
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    // Bypass VPN / Clash / system HTTP proxy for local 127.0.0.1 /api/icons/*
                    // while keeping normal system routing for external HTTPS icon URLs.
                    .proxySelector(
                        object : ProxySelector() {
                            override fun select(uri: URI?): List<Proxy> {
                                val host = uri?.host?.lowercase().orEmpty()
                                if (host == "127.0.0.1" || host == "localhost" || host == "::1") {
                                    return listOf(Proxy.NO_PROXY)
                                }
                                return runCatching { systemProxySelector?.select(uri) }
                                    .getOrNull()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: listOf(Proxy.NO_PROXY)
                            }

                            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
                                runCatching { systemProxySelector?.connectFailed(uri, sa, ioe) }
                            }
                        },
                    )
                    .build()

                ImageLoader.Builder(context.applicationContext)
                    .okHttpClient(okHttp)
                    .components {
                        add(IcoDecoder.Factory())
                        add(SvgDecoder.Factory())
                    }
                    .crossfade(false)
                    .build()
                    .also { loader = it }
            }
        }
    }

    fun clearMemoryCache() {
        runCatching { loader?.memoryCache?.clear() }
    }
}

private class IcoDecoder(
    private val result: SourceResult,
    private val options: Options,
) : Decoder {
    override suspend fun decode(): DecodeResult {
        val source = result.source.source()
        if (source.request(MAX_ICO_BYTES.toLong() + 1L)) {
            throw IOException("ICO icon exceeds 1 MB limit")
        }
        val bytes = source.readByteArray()
        val pngBytes = extractLargestPngEntry(bytes)
        val bitmap = if (pngBytes != null) {
            BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
        } else {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } ?: throw IOException("Unable to decode ICO icon")
        return DecodeResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = false,
        )
    }

    private fun extractLargestPngEntry(data: ByteArray): ByteArray? {
        if (data.size < 6) return null
        val count = u16le(data, 4)
        if (count <= 0 || 6 + count * 16 > data.size) return null
        var bestSlice: ByteArray? = null
        var bestArea = -1
        for (i in 0 until count) {
            val base = 6 + i * 16
            val w = if (data[base].toInt() and 0xFF == 0) 256 else data[base].toInt() and 0xFF
            val h = if (data[base + 1].toInt() and 0xFF == 0) 256 else data[base + 1].toInt() and 0xFF
            val size = u32le(data, base + 8)
            val offset = u32le(data, base + 12)
            if (size <= 8 || offset < 0 || offset.toLong() + size.toLong() > data.size.toLong()) continue
            if (isPngHeader(data, offset)) {
                val area = w * h
                if (area > bestArea || (area == bestArea && size > (bestSlice?.size ?: 0))) {
                    bestArea = area
                    bestSlice = data.copyOfRange(offset, offset + size)
                }
            }
        }
        return bestSlice
    }

    private fun isPngHeader(data: ByteArray, offset: Int): Boolean {
        if (offset + 8 > data.size) return false
        return (data[offset].toInt() and 0xFF) == 0x89 &&
            data[offset + 1] == 0x50.toByte() &&
            data[offset + 2] == 0x4E.toByte() &&
            data[offset + 3] == 0x47.toByte() &&
            data[offset + 4] == 0x0D.toByte() &&
            data[offset + 5] == 0x0A.toByte() &&
            data[offset + 6] == 0x1A.toByte() &&
            data[offset + 7] == 0x0A.toByte()
    }

    private fun u16le(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32le(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)

    class Factory : Decoder.Factory {
        override fun create(
            result: SourceResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder? {
            val peek = result.source.source().peek()
            if (!peek.request(6L)) return null
            val header = peek.readByteArray(6L)
            val isIco = header[0] == 0.toByte() &&
                header[1] == 0.toByte() &&
                header[2] == 1.toByte() &&
                header[3] == 0.toByte() &&
                ((header[4].toInt() and 0xFF) or ((header[5].toInt() and 0xFF) shl 8)) > 0
            return if (isIco) IcoDecoder(result, options) else null
        }
    }

    private companion object {
        const val MAX_ICO_BYTES = 1 shl 20
    }
}

fun clearBrandIconMemoryCache() {
    BrandIconCache.clearMemoryCache()
}

@Composable
fun BrandIconTile(
    iconHint: String,
    idHint: String,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    fallbackIcon: ImageVector = Icons.Rounded.Extension,
    displayName: String = "",
    size: Dp = 36.dp,
    iconPadding: Dp = 6.dp,
) {
    val context = LocalContext.current
    val apple = LocalApplePalette.current
    val endpoint = LocalBrandIconEndpoint.current
    val assets = remember(context) { BrandIconCache.assets(context) }
    val imageLoader = remember(context) { BrandIconCache.imageLoader(context) }
    val isExplicitIcon = remember(iconHint) { BrandIconResolver.isExplicitImageIcon(iconHint) }
    val coreIconFile = remember(iconHint) { BrandIconResolver.extractCoreIconFileName(iconHint) }
    val dataImageBytes = remember(iconHint) { BrandIconResolver.decodeDataImageBytes(iconHint) }
    val remoteUrl = remember(iconHint) {
        iconHint.trim().takeIf { BrandIconResolver.isRemoteUrl(it) }
    }

    // Wait until management Cookie is populated before firing /api/icons/* so we never
    // permanently latch a 401 failure during early startup.
    val coreIconUrl = remember(coreIconFile, endpoint.managementBaseUrl, endpoint.cookieHeader) {
        if (coreIconFile != null && endpoint.managementBaseUrl.isNotBlank() && endpoint.cookieHeader.isNotBlank()) {
            val encoded = URLEncoder.encode(coreIconFile, "UTF-8").replace("+", "%20")
            "${endpoint.managementBaseUrl.trimEnd('/')}/api/icons/$encoded"
        } else {
            null
        }
    }

    val primaryExplicitData: Any? = coreIconUrl ?: dataImageBytes ?: remoteUrl
    val resolved = remember(iconHint, idHint, assets, isExplicitIcon) {
        if (isExplicitIcon) {
            BrandIconResolver.resolve(iconHint = "", idHint = idHint, availableAssets = assets)
        } else {
            BrandIconResolver.resolve(iconHint = iconHint, idHint = idHint, availableAssets = assets)
        }
    }

    var explicitLoadFailed by remember(primaryExplicitData, endpoint.cookieHeader) { mutableStateOf(false) }
    var fallbackLoadFailed by remember(resolved?.assetUri) { mutableStateOf(false) }

    // Explicit upstream icons (file:, data:image/, https://) always take precedence over idHint
    // guessing so custom provider/plugin marks are never overridden. While coreIconFile awaits
    // the management Cookie on cold start, render the neutral monogram instead of flashing a
    // different brand's logo.
    val useExplicit = isExplicitIcon && primaryExplicitData != null && !explicitLoadFailed
    val activeResolved = when {
        useExplicit -> null
        isExplicitIcon && primaryExplicitData == null && coreIconFile != null -> null
        !fallbackLoadFailed -> resolved
        else -> null
    }
    val imageData: Any? = when {
        useExplicit -> primaryExplicitData
        activeResolved != null -> activeResolved.assetUri
        else -> null
    }

    if (imageData == null) {
        val label = displayName.trim().ifBlank { idHint.trim() }
        if (label.isNotBlank()) {
            val monogram = remember(label, idHint) { BrandIconResolver.monogramFor(label, idHint) }
            Box(
                modifier = modifier
                    .size(size)
                    .clip(RoundedCornerShape(10.dp))
                    .background(fallbackColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = monogram,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = if (monogram.length >= 2) (size.value * 0.36f).sp else (size.value * 0.44f).sp,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        } else {
            AppleSquircleIcon(
                icon = fallbackIcon,
                backgroundColor = fallbackColor,
                modifier = modifier,
                size = size,
                iconSize = size * 0.54f,
            )
        }
        return
    }

    val isExternalUnclassified = useExplicit
    val dataIsMonochromeSvg = remember(dataImageBytes, useExplicit) {
        useExplicit &&
            dataImageBytes != null &&
            imageData === dataImageBytes &&
            BrandIconResolver.isLikelyMonochromeSvgBytes(dataImageBytes)
    }
    val shouldTintMonochrome = activeResolved?.isMonochrome == true || dataIsMonochromeSvg
    // For unknown core/remote icons in Dark Mode (which may be dark-ink SVGs/PNGs without
    // monochrome metadata), use a soft light-neutral backing so black marks stay legible.
    val tileBg = when {
        !apple.isDark -> Color(0xFFF5F5F7)
        isExternalUnclassified && !dataIsMonochromeSvg -> Color(0xFFE5E5EA)
        else -> Color(0xFF2C2C2E)
    }
    val tileBorder = apple.separator.copy(alpha = if (apple.isDark) 0.45f else 0.35f)
    val monoTint = if (apple.isDark) Color.White else Color(0xFF1C1C1E)
    val isRaster = if (useExplicit) {
        BrandIconResolver.isLikelyRasterIconHint(iconHint)
    } else {
        activeResolved?.assetFileName?.endsWith(".png", ignoreCase = true) == true
    }
    val actualPadding = if (isRaster) 3.dp else iconPadding

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(10.dp),
        color = tileBg,
        border = BorderStroke(0.5.dp, tileBorder),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(actualPadding),
        ) {
            val request = remember(imageData, endpoint.cookieHeader) {
                ImageRequest.Builder(context)
                    .data(imageData)
                    .apply {
                        if (coreIconUrl != null && imageData == coreIconUrl && endpoint.cookieHeader.isNotBlank()) {
                            addHeader("Cookie", endpoint.cookieHeader)
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = {
                    if (useExplicit) {
                        explicitLoadFailed = true
                    } else {
                        fallbackLoadFailed = true
                    }
                },
                colorFilter = if (shouldTintMonochrome) {
                    ColorFilter.tint(monoTint)
                } else {
                    null
                },
                modifier = Modifier.size(size - actualPadding * 2),
            )
        }
    }
}
