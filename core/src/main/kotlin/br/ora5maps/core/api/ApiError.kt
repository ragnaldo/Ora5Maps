package br.ora5maps.core.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.IOException

sealed class ApiError(msg: String, cause: Throwable? = null) : Exception(msg, cause) {
    /** Chave ausente, errada ou sem permissão (HTTP 401/403). */
    class Unauthorized(val service: String) : ApiError("Chave recusada: $service")
    class Network(cause: Throwable) : ApiError("Sem conexão", cause)
    class Http(val code: Int) : ApiError("HTTP $code")
    /** Corpo que não é o JSON esperado (manutenção, portal de Wi-Fi). */
    class BadResponse(service: String, cause: Throwable) : ApiError("Resposta inválida: $service", cause)
}

/** Executa no IO e traduz falhas em [ApiError]. */
internal suspend fun <T> OkHttpClient.fetch(request: Request, service: String, read: (ResponseBody) -> T): T =
    withContext(Dispatchers.IO) {
        try {
            newCall(request).execute().use { r ->
                when {
                    r.code == 401 || r.code == 403 -> throw ApiError.Unauthorized(service)
                    !r.isSuccessful -> throw ApiError.Http(r.code)
                    else -> read(r.body ?: throw ApiError.Http(r.code))
                }
            }
        } catch (e: IOException) {
            throw ApiError.Network(e)
        } catch (e: IllegalArgumentException) {
            // SerializationException é IllegalArgumentException: corpo fora do formato esperado.
            throw ApiError.BadResponse(service, e)
        }
    }
