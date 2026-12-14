package com.rainsoundsleep.app.audio

enum class LayerCategory(val title: String) {
    RAIN("Regen"),
    AMBIENCE("Atmosphäre"),
    SYNTH("Synthese – endlos & ohne Wiederholung"),
}

enum class LayerKind { RECORDING, SYNTH_RAIN, SYNTH_DRIPS, SYNTH_BROWN, SYNTH_PINK, SYNTH_BOWL, SYNTH_PAD, SYNTH_OCEAN }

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
        LayerDef("rain_spring", "Frühlingsregen", "Ruhiger, gleichmäßiger Landregen – voll und natürlich, ohne harte Tropfen.", LayerCategory.RAIN, calibrationDb = 3f),
        LayerDef("rain_warm", "Warmer Regen", "Dichter, dunkler, ganz gleichmäßiger Regen – weich wie ein Teppich.", LayerCategory.RAIN, calibrationDb = 3f),
        LayerDef("rain_near", "Regen ganz nah", "Binaural aufgenommen: weiche Tropfen rund um dich – am schönsten mit Kopfhörern.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_roof", "Regen auf Ziegeldach", "Gleichmäßiger, warmer Landregen – der Klassiker zum Einschlafen.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_window", "Regen am Fenster", "Tropfen prasseln an die halb offene Scheibe.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_soft", "Sanfter Regen", "Leiser, feiner Nieselregen mit einzelnen Tropfen.", LayerCategory.RAIN, calibrationDb = 6.4f),
        LayerDef("rain_garden", "Regen im Garten", "Weiter, offener Regen mit viel Raum.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_heavy", "Starkregen", "Dichter, gleichmäßiger Platzregen auf ein großes Vordach.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_storm", "Gewitterregen", "Echter Regen aus einem Sommergewitter in Tübingen.", LayerCategory.RAIN, calibrationDb = 5f),
        LayerDef("rain_rooftop", "Regen auf dem Dach", "Nahe Tropfen auf dem Dach über dir.", LayerCategory.RAIN, calibrationDb = 0f),
        LayerDef("rain_tent", "Regen aufs Zelt", "Kräftiges Trommeln auf ein kleines Zelt – geborgen und trocken.", LayerCategory.RAIN, calibrationDb = 2.0f),
        LayerDef("rain_umbrella", "Unterm Regenschirm", "Tippeln auf dem Schirm, nahe Tropfen von der Regenrinne.", LayerCategory.RAIN, calibrationDb = 1.6f),
        LayerDef("rain_forest", "Regen auf großen Blättern", "Feiner Regen auf Bananenblättern – weit, ruhig, sehr räumlich.", LayerCategory.RAIN, calibrationDb = 3.5f),
        LayerDef("rain_woods", "Regen im Wald", "Regen im Laubwald, Tropfen fallen von den Bäumen.", LayerCategory.RAIN, calibrationDb = 8.0f),
        LayerDef("rain_leaves", "Blätterregen", "Ganz nah aufgenommen: hell, klar und fein – Regen auf Laub direkt vor dir.", LayerCategory.RAIN, calibrationDb = 8.0f),
        LayerDef("rain_coast", "Regen an der Küste", "Landregen im Freien, in der Ferne rauscht das Meer.", LayerCategory.RAIN, calibrationDb = 2.0f),
        LayerDef("rain_skylight", "Regen aufs Dachfenster", "Regen auf Dach und Dachfenster, gehört von drinnen.", LayerCategory.RAIN, calibrationDb = 1.0f),

        LayerDef("wind", "Wind", "Wind in Büschen und Zweigen.", LayerCategory.AMBIENCE, calibrationDb = 0f),
        LayerDef("fireplace", "Kaminfeuer", "Knisterndes Feuer, binaural aufgenommen – mit Kopfhörern ganz nah.", LayerCategory.AMBIENCE, calibrationDb = 8.0f, inside = true),
        LayerDef("stream", "Bach", "Ein kleiner Bach, der vom Regen anschwillt.", LayerCategory.AMBIENCE, calibrationDb = 0f),
        LayerDef("waves", "Meeresrauschen", "Wellen an einer Pazifikküste.", LayerCategory.AMBIENCE, calibrationDb = 0f),
        LayerDef("crickets", "Grillen", "Sommernacht, wenn der Regen nachlässt.", LayerCategory.AMBIENCE, calibrationDb = -7f),
        LayerDef("birds", "Morgenvögel", "Stiller Wald am Morgen mit einzelnen Vögeln.", LayerCategory.AMBIENCE, calibrationDb = -2f),

        LayerDef("synth_rain", "Endlos-Regen", "In Echtzeit erzeugter Regen nach dem Spektrum echter Aufnahmen – wiederholt sich nie.", LayerCategory.SYNTH, LayerKind.SYNTH_RAIN),
        LayerDef("synth_drips", "Tropfende Regenrinne", "Einzelne Tropfen fallen in eine Pfütze.", LayerCategory.SYNTH, LayerKind.SYNTH_DRIPS),
        LayerDef("synth_brown", "Tiefes Rauschen", "Weiches braunes Rauschen – überdeckt Störgeräusche.", LayerCategory.SYNTH, LayerKind.SYNTH_BROWN),
        LayerDef("synth_pink", "Rosa Rauschen", "Gleichmäßig wie Landregen. In Studien mit tieferem Schlaf verbunden.", LayerCategory.SYNTH, LayerKind.SYNTH_PINK),
        LayerDef("synth_ocean", "Meeresatmen", "Eine Welle, die mit dir atmet: sie rollt beim Einatmen heran und zieht sich beim Ausatmen zurück.", LayerCategory.SYNTH, LayerKind.SYNTH_OCEAN),
        LayerDef("synth_pad", "Klangteppich", "Ein warmer Akkord, der mit dir atmet: beim Einatmen blüht er auf, beim Ausatmen wird er still und tief.", LayerCategory.SYNTH, LayerKind.SYNTH_PAD),
        LayerDef("synth_bowl", "Klangschalen", "Sanfte Schläge auf drei Klangschalen, die lange nachklingen – zum Meditieren und Aufwachen.", LayerCategory.SYNTH, LayerKind.SYNTH_BOWL),
    )

    val byId = layers.associateBy { it.id }

    /** Thunder one-shots, full-band field recordings: close cracks, mid-distance strikes, far rolls. */
    val thunderNear = (1..8).map { "thunder_near_$it" }
    val thunderMid = (1..3).map { "thunder_mid_$it" }
    val thunderFar = (1..5).map { "thunder_far_$it" }

    val allAssets: List<String> = layers.filter { it.kind == LayerKind.RECORDING }.map { it.id } + thunderNear + thunderMid + thunderFar
}
