package com.example.data.remote

import com.example.domain.model.BroadcastNetwork
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PlayStoreLogoResolverTest {

  @Test
  fun `extractPlayStoreIconFromHtml parses og_image regardless of attribute order`() {
    val htmlForward =
      """
      <html><head>
        <meta property="og:image" content="https://play-lh.googleusercontent.com/espn_icon_123=w240-h480-rw" />
      </head></html>
      """
        .trimIndent()
    val htmlReverse =
      """
      <html><head>
        <meta content="https://play-lh.googleusercontent.com/paramount_icon_456" property="og:image">
      </head></html>
      """
        .trimIndent()

    assertEquals(
      "https://play-lh.googleusercontent.com/espn_icon_123=w240-h480-rw",
      PlayStoreLogoResolver.extractPlayStoreIconFromHtml(htmlForward),
    )
    assertEquals(
      "https://play-lh.googleusercontent.com/paramount_icon_456",
      PlayStoreLogoResolver.extractPlayStoreIconFromHtml(htmlReverse),
    )
  }

  @Test
  fun `resolve fetches Play Store logo dynamically and caches subsequent requests`() = runTest {
    var networkCallCount = 0
    val client =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          networkCallCount++
          val html =
            """<html><head><meta property="og:image" content="https://play-lh.googleusercontent.com/paramount_logo_url"></head></html>"""
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(html.toResponseBody("text/html".toMediaType()))
            .build()
        }
        .build()

    val resolver = PlayStoreLogoResolver(client)

    val first = resolver.resolve(BroadcastNetwork(name = "Paramount+", market = "streaming"))
    assertEquals("https://play-lh.googleusercontent.com/paramount_logo_url", first.logoUrl)
    assertEquals("com.cbs.app", first.playStorePackageId)
    assertNotNull(first.serviceUrl)
    assertEquals(1, networkCallCount)

    // Second call for same service/package hits in-memory cache
    val second = resolver.resolve(BroadcastNetwork(name = "Paramount+"))
    assertEquals("https://play-lh.googleusercontent.com/paramount_logo_url", second.logoUrl)
    assertEquals(1, networkCallCount)
  }

  @Test
  fun `BroadcastServiceCatalog maps ESPN and Paramount+ to their Play Store packages`() {
    assertEquals("com.espn.score_center", BroadcastServiceCatalog.find("ESPN")?.playStorePackageId)
    assertEquals("com.espn.score_center", BroadcastServiceCatalog.find("ESPN+")?.playStorePackageId)
    assertEquals("com.cbs.app", BroadcastServiceCatalog.find("Paramount+")?.playStorePackageId)
    assertEquals("com.peacocktv.peacockandroid", BroadcastServiceCatalog.find("Peacock")?.playStorePackageId)
  }

  @Test
  fun `BroadcastServiceCatalog translates broadcast networks to their streaming apps`() {
    val nbc = BroadcastServiceCatalog.translateToStreamingApp(BroadcastNetwork(name = "NBC"))
    assertEquals("Peacock", nbc.name)
    assertEquals("com.peacocktv.peacockandroid", nbc.playStorePackageId)

    val cbs = BroadcastServiceCatalog.translateToStreamingApp(BroadcastNetwork(name = "CBS"))
    assertEquals("Paramount+", cbs.name)
    assertEquals("com.cbs.app", cbs.playStorePackageId)

    val alreadyStreaming = BroadcastServiceCatalog.translateToStreamingApp(BroadcastNetwork(name = "ESPN+"))
    assertEquals("ESPN+", alreadyStreaming.name)
  }
}
