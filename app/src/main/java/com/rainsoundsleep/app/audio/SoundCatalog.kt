package com.rainsoundsleep.app.audio

enum class LayerCategory(val title: String) {
    RAIN("Regen"),
    AMBIENCE("Atmosphäre"),
    SYNTH("Synthese – endlos & ohne Wiederholung"),
}

enum class LayerKind { RECORDING, SYNTH_RAIN, SYNTH_DRIPS, SYNTH_BROWN, SYNTH_PINK, SYNTH_BOWL }

/**
 * @param calibrationDb brings every recording to the same perceived loudness (measured EBU R128, see tools/).
 * @param inside sounds that happen inside the room – not muffled by the "Drinnen" perspective.
 */
data class LayerDef(
    val id: String,
    val name: String,
    val description: String,
    val category: LayerCategory,
    val kind: LayerKind = LayerKind.RECORDING,
    val calibrationDb: Float = 0f,
    val inside: Boolean = false,
)

object SoundCatalog {
    val layers = listOf(
        LayerDef("rain_roof", "Regen auf Ziegeldach", "Gleichmäßiger, warmer Landregen – der Klassiker zum Einschlafen.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_window", "Regen am Fenster", "Tropfen prasseln an die halb offene Scheibe.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_soft", "Sanfter Regen", "Leiser, feiner Nieselregen mit einzelnen Tropfen.", LayerCategory.RAIN, calibrationDb = 7f),
        LayerDef("rain_garden", "Regen im Garten", "Weiter, offener Regen mit viel Raum.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_heavy", "Starkregen", "Dichter, kräftiger Platzregen.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_storm", "Gewitterregen", "Echter Regen aus einem Sommergewitter in Tübingen.", LayerCategory.RAIN, calibrationDb = 5f),
        LayerDef("rain_rooftop", "Regen auf dem Dach", "Nahe Tropfen auf dem Dach über dir.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_tent", "Regen aufs Zelt", "Gedämpftes Trommeln auf der Zeltplane.", LayerCategory.RAIN, calibrationDb = 9.9f),
        LayerDef("rain_umbrella", "Unterm Regenschirm", "Helles Tippeln auf Stoff, ganz nah.", LayerCategory.RAIN, calibrationDb = 11.5f),
        LayerDef("rain_forest", "Regen im Wald", "Tropfen auf Blättern, tiefer im Wald.", LayerCategory.RAIN, calibrationDb = 14.7f),

        LayerDef("wind", "Wind", "Wind in Büschen und Zweigen.", LayerCategory.AMBIENCE, calibrationDb = 0f),
        LayerDef("fireplace", "Kaminfeuer", "Knisterndes Feuer im Raum.", LayerCategory.AMBIENCE, calibrationDb = 18.6f, inside = true),
        LayerDef("stream", "Bach", "Ein kleiner Bach, der vom Regen anschwillt.", LayerCategory.AMBIENCE, calibrationDb = 0f),
        LayerDef("waves", "Meeresrauschen", "Wellen an einer Pazifikküste.", LayerCategory.AMBIENCE, calibrationDb = 0f),
        LayerDef("crickets", "Grillen", "Sommernacht, wenn der Regen nachlässt.", LayerCategory.AMBIENCE, calibrationDb = -7f),
        LayerDef("birds", "Morgenvögel", "Stiller Wald am Morgen mit einzelnen Vögeln.", LayerCategory.AMBIENCE, calibrationDb = -2f),

        LayerDef("synth_rain", "Endlos-Regen", "In Echtzeit erzeugter Regen nach dem Spektrum echter Aufnahmen – wiederholt sich nie.", LayerCategory.SYNTH, LayerKind.SYNTH_RAIN),
        LayerDef("synth_drips", "Tropfende Regenrinne", "Einzelne Tropfen fallen in eine Pfütze.", LayerCategory.SYNTH, LayerKind.SYNTH_DRIPS),
        LayerDef("synth_brown", "Tiefes Rauschen", "Weiches braunes Rauschen – überdeckt Störgeräusche.", LayerCategory.SYNTH, LayerKind.SYNTH_BROWN),
        LayerDef("synth_pink", "Rosa Rauschen", "Gleichmäßig wie Landregen. In Studien mit tieferem Schlaf verbunden.", LayerCategory.SYNTH, LayerKind.SYNTH_PINK),
        LayerDef("synth_bowl", "Klangschalen", "Sanfte Schläge auf drei Klangschalen, die lange nachklingen – zum Meditieren und Aufwachen.", LayerCategory.SYNTH, LayerKind.SYNTH_BOWL),
    )

    val byId = layers.associateBy { it.id }

    /** Thunder one-shots: near strikes (clean recordings) and rolls (from a real storm). */
    val thunderNear = listOf("thunder_near_1", "thunder_near_2", "thunder_near_3")
    val thunderRolls = listOf("thunder_roll_1", "thunder_roll_2", "thunder_roll_3", "thunder_roll_4", "thunder_roll_5", "thunder_roll_6")

    val allAssets: List<String> = layers.filter { it.kind == LayerKind.RECORDING }.map { it.id } + thunderNear + thunderRolls
}
