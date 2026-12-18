package br.ora5maps.core.station

/** Lê preço por kWh de textos livres como "R$ 2,10/kWh" ou "2.10 por kWh", sem depender do idioma do celular. */
object PriceParser {
    private val PER_KWH = Regex(
        """(\d+(?:[.,]\d+)?)\s*(?:BRL|R\$|reais)?\s*(?:/|por|per)?\s*kwh""",
        RegexOption.IGNORE_CASE,
    )

    fun perKwh(text: String?): Double? {
        if (text.isNullOrBlank()) return null
        val m = PER_KWH.find(text) ?: return null
        return m.groupValues[1].replace(',', '.').toDoubleOrNull()
    }
}
