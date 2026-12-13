package com.bettermyskoda.core.model

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** A named paint with the reference sRGB value it is compared against. */
data class VehiclePaint(
    val name: String,
    val hex: Int,
)

/**
 * Reference tones for the paints Škoda has used recently. They are approximations chosen to be
 * recognisable under the studio lighting of a render, not official colour values: the name is a
 * suggestion the owner can confirm or override, never something the app acts on.
 */
private val skodaPaints = listOf(
    VehiclePaint("Candy White", 0xF2F2F0),
    VehiclePaint("Moon White", 0xE6E8E4),
    VehiclePaint("Brilliant Silver", 0xBFC3C7),
    VehiclePaint("Arctic Silver", 0xCBD0D4),
    VehiclePaint("Steel Grey", 0x7A7F84),
    VehiclePaint("Quartz Grey", 0x8E9296),
    VehiclePaint("Meteor Grey", 0x5E6266),
    VehiclePaint("Graphite Grey", 0x4E5256),
    VehiclePaint("Black Magic", 0x191B1D),
    VehiclePaint("Deep Black", 0x0D0E10),
    VehiclePaint("Race Blue", 0x1E4F8A),
    VehiclePaint("Energy Blue", 0x0C6FB8),
    VehiclePaint("Denim Blue", 0x33536E),
    VehiclePaint("Lava Blue", 0x1F3F5E),
    VehiclePaint("Petrol Blue", 0x2C4A63),
    VehiclePaint("Mamba Green", 0x1E5B3C),
    VehiclePaint("Emerald Green", 0x1A463A),
    VehiclePaint("Rallye Green", 0x6F9A2E),
    VehiclePaint("Velvet Red", 0x7C2030),
    VehiclePaint("Tornado Red", 0xC4172B),
    VehiclePaint("Rio Red", 0xA2151E),
    VehiclePaint("Phoenix Orange", 0xC25A20),
    VehiclePaint("Ice Tea Beige", 0xC6B294),
    VehiclePaint("Cappuccino Beige", 0xB5A184),
    VehiclePaint("Magnetic Brown", 0x4A382A),
)

/**
 * Nearest known paint for a colour sampled from a render (0xRRGGBB), or null when it is too far
 * from anything in the table. Comparison happens in Lab: lightness is discounted and the chroma
 * slightly boosted, because a lit render shades one paint from highlight to shadow and loses
 * saturation in the process. Whites, silvers, greys and blacks are only compared with each other,
 * so a dark grey is never named a dark blue.
 */
fun matchSkodaPaint(rgb: Int): VehiclePaint? {
    val raw = rgb.toLab()
    val sampleIsGrey = raw.chroma < 8.0
    val sample = if (sampleIsGrey) raw else Lab(raw.l, raw.a * 1.2, raw.b * 1.2)
    var best: VehiclePaint? = null
    var bestDistance = Double.MAX_VALUE
    for (paint in skodaPaints) {
        val reference = paint.hex.toLab()
        if (sampleIsGrey != (reference.chroma < 8.0)) continue
        val lightness = (sample.l - reference.l) * 0.45
        val greenRed = sample.a - reference.a
        val blueYellow = sample.b - reference.b
        val distance = sqrt(lightness * lightness + greenRed * greenRed + blueYellow * blueYellow)
        if (distance < bestDistance) {
            bestDistance = distance
            best = paint
        }
    }
    return if (bestDistance <= if (sampleIsGrey) 14.0 else 30.0) best else null
}

private class Lab(val l: Double, val a: Double, val b: Double) {
    val chroma: Double get() = sqrt(a * a + b * b)
}

private fun Int.toLab(): Lab {
    val r = linear(((this shr 16) and 0xFF) / 255.0)
    val g = linear(((this shr 8) and 0xFF) / 255.0)
    val b = linear((this and 0xFF) / 255.0)
    val x = pivot((r * 0.4124 + g * 0.3576 + b * 0.1805) / 0.95047)
    val y = pivot(r * 0.2126 + g * 0.7152 + b * 0.0722)
    val z = pivot((r * 0.0193 + g * 0.1192 + b * 0.9505) / 1.08883)
    return Lab(116 * y - 16, 500 * (x - y), 200 * (y - z))
}

private fun linear(channel: Double): Double =
    if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

private fun pivot(value: Double): Double =
    if (value > 0.008856) cbrt(value) else 7.787 * value + 16.0 / 116.0
