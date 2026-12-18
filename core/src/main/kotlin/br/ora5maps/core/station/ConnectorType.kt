package br.ora5maps.core.station

import kotlinx.serialization.Serializable

@Serializable
enum class ConnectorType { CCS2, TYPE2, CHADEMO, GBT, TYPE1, CCS1, OTHER }
