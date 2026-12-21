package com.example.data.remote

import com.example.domain.model.BroadcastNetwork
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request

interface NetworkLogoResolver {
  suspend fun resolve(network: BroadcastNetwork): BroadcastNetwork
}

class PlayStoreLogoResolver(
  private val okHttpClient: OkHttpClient,
) : NetworkLogoResolver {

  private val logoCache = ConcurrentHashMap<String, String>()

  override suspend fun resolve(network: BroadcastNetwork): BroadcastNetwork {
    val streamingNetwork = BroadcastServiceCatalog.translateToStreamingApp(network)
    val serviceInfo = BroadcastServiceCatalog.find(streamingNetwork.name)
    val packageId = streamingNetwork.playStorePackageId ?: serviceInfo?.playStorePackageId
    val serviceUrl =
      streamingNetwork.serviceUrl
        ?: serviceInfo?.watchUrl
        ?: packageId?.let { "https://play.google.com/store/apps/details?id=$it" }

    val cacheKey = packageId ?: streamingNetwork.name.trim().lowercase()
    val cachedLogo = logoCache[cacheKey]
    if (cachedLogo != null) {
      return streamingNetwork.copy(
        logoUrl = cachedLogo,
        playStorePackageId = packageId,
        serviceUrl = serviceUrl,
      )
    }

    val fetchedPlayStoreLogo =
      if (packageId != null) {
        fetchPlayStoreIconUrl(packageId)
      } else {
        null
      }

    val resolvedLogo =
      fetchedPlayStoreLogo
        ?: run {
          val domain =
            serviceInfo?.domain ?: BroadcastServiceCatalog.fallbackDomain(streamingNetwork.name)
          "https://www.google.com/s2/favicons?domain=$domain&sz=128"
        }

    logoCache[cacheKey] = resolvedLogo

    return streamingNetwork.copy(
      logoUrl = resolvedLogo,
      playStorePackageId = packageId,
      serviceUrl = serviceUrl,
    )
  }

  private fun fetchPlayStoreIconUrl(packageId: String): String? {
    return try {
      val request =
        Request.Builder()
          .url("https://play.google.com/store/apps/details?id=$packageId&hl=en&gl=us")
          .header(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
          )
          .build()
      okHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return null
        val html = response.body?.string() ?: return null
        extractPlayStoreIconFromHtml(html)
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Exception) {
      null
    }
  }

  companion object {
    private val OG_IMAGE_FORWARD =
      Regex("""<meta[^>]*property=["']og:image["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val OG_IMAGE_REVERSE =
      Regex("""<meta[^>]*content=["']([^"']+)["'][^>]*property=["']og:image["']""", RegexOption.IGNORE_CASE)
    private val PLAY_LH_ICON =
      Regex("""https://play-lh\.googleusercontent\.com/[A-Za-z0-9_-]+(?:=[^"'\s<]+)?""")

    fun extractPlayStoreIconFromHtml(html: String): String? {
      val ogUrl =
        OG_IMAGE_FORWARD.find(html)?.groupValues?.getOrNull(1)
          ?: OG_IMAGE_REVERSE.find(html)?.groupValues?.getOrNull(1)
      if (!ogUrl.isNullOrBlank()) return ogUrl
      return PLAY_LH_ICON.find(html)?.value
    }
  }
}
