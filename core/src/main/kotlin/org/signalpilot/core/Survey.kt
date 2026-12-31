package org.signalpilot.core

data class Floor(
    val name: String = "Room", val columns: Int = 4, val rows: Int = 4,
    val walls: Set<Int> = emptySet(),
    val layers: Map<Radio, Map<Int, Int>> = emptyMap()
) {
    val cells get() = 0 until columns * rows
    init {
        require(columns in 2..6 && rows in 2..8 && name.length <= 32)
        require(walls.all { it in cells })
        require(layers.all { (radio, data) ->
            data.all { (cell, dbm) -> cell in cells && cell !in walls && Reading(radio, dbm).strength != null }
        })
    }
    fun label(cell: Int) = "${'A' + cell % columns}${1 + cell / columns}"
    fun layer(radio: Radio) = layers[radio].orEmpty()
    fun mark(cell: Int, reading: Reading): Floor {
        val strength = reading.strength ?: return this
        require(cell in cells && cell !in walls)
        return copy(layers = layers + (reading.radio to (layer(reading.radio) + (cell to strength))))
    }
    fun best(radio: Radio) = layer(radio).maxByOrNull { it.value }?.key
    fun weak(radio: Radio) = layer(radio).filterValues { Reading(radio, it).weakSignal }.keys
    fun change(previous: Floor, radio: Radio): Double? {
        if (copy(layers = emptyMap()) != previous.copy(layers = emptyMap())) return null
        val deltas = layer(radio).mapNotNull { (i, now) -> previous.layer(radio)[i]?.let { now - it } }
        return deltas.takeIf { it.isNotEmpty() }?.average()
    }
    // A trial position near the weak spots, keeping strong measured spots in reach.
    fun routerTrial(): Int? {
        val weak = weak(Radio.WIFI)
        val points = layer(Radio.WIFI)
        if (weak.isEmpty() || points.size < 3) return null
        return cells.filterNot { it in walls }.minByOrNull { candidate ->
            points.keys.sumOf {
                val dx = candidate % columns - it % columns
                val dy = candidate / columns - it / columns
                (dx * dx + dy * dy) * (if (it in weak) 2 else 1)
            }
        }
    }
}

data class AirSignal(val mhz: Int, val dbm: Int, val width: Int = 20, val center: Int = mhz)
data class AirChannel(val number: Int, val mhz: Int, val count: Int, val overlap: Int, val pressure: Int)

fun channels(signals: List<AirSignal>): List<AirChannel> {
    val valid = signals.filter { it.dbm in -126..-1 }
    val candidates = valid.map { it.mhz }.toMutableSet()
    if (candidates.any { it in 2412..2484 }) candidates.addAll(listOf(2412, 2437, 2462))
    return candidates.sorted().mapNotNull { f ->
        val channel = when (f) {
            2484 -> 14
            in 2412..2472 -> (f - 2407) / 5
            in 5005..5895 -> (f - 5000) / 5
            5935 -> 2
            in 5955..7115 -> (f - 5950) / 5
            else -> return@mapNotNull null
        }
        val nearby = valid.filter { kotlin.math.abs(it.center - f) < 10 + it.width / 2 }
        AirChannel(channel, f, valid.count { it.mhz == f }, nearby.size,
            nearby.sumOf { (it.dbm + 100).coerceAtLeast(1) })
    }
}
