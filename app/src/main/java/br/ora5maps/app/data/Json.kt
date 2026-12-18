package br.ora5maps.app.data

import kotlinx.serialization.json.Json

/** JSON do app: tolera campos novos ou removidos entre versões. */
val appJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}
