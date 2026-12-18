package br.ora5maps.core.api

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse

fun fixture(name: String): String =
    requireNotNull(ApiError::class.java.getResource("/$name")) { "fixture $name" }.readText()

fun json(name: String) = MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(fixture(name))

val testHttp = OkHttpClient()
