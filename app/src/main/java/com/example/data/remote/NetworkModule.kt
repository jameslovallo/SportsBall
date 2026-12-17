package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

object NetworkModule {
  private const val ESPN_BASE_URL = "https://site.api.espn.com/"
  private const val THESPORTSDB_BASE_URL = "https://www.thesportsdb.com/"

  fun createMoshi(): Moshi =
    Moshi.Builder()
      .add(String::class.java, FlexibleStringAdapter().nullSafe())
      .addLast(KotlinJsonAdapterFactory())
      .build()

  fun createOkHttpClient(): OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .addInterceptor { chain ->
        val request =
          chain.request().newBuilder().header("User-Agent", "SportsBall-Android/1.0").build()
        chain.proceed(request)
      }
      .build()

  fun createEspnApiService(
    okHttpClient: OkHttpClient = createOkHttpClient(),
    moshi: Moshi = createMoshi(),
  ): EspnApiService =
    Retrofit.Builder()
      .baseUrl(ESPN_BASE_URL)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(EspnApiService::class.java)

  fun createTheSportsDbApiService(
    okHttpClient: OkHttpClient = createOkHttpClient(),
    moshi: Moshi = createMoshi(),
  ): TheSportsDbApiService =
    Retrofit.Builder()
      .baseUrl(THESPORTSDB_BASE_URL)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(TheSportsDbApiService::class.java)
}
