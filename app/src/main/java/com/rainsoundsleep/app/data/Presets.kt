package com.rainsoundsleep.app.data

/** Built-in scenes shown on the dashboard. */
object Presets {
    val all = listOf(
        Mix(
            id = "preset_landregen", name = "Sanfter Landregen", icon = "rain",
            description = "Gleichmäßiger Regen auf dem Dach",
            volumes = mapOf("rain_roof" to 0.75f, "rain_soft" to 0.35f), liveliness = 0.5f,
        ),
        Mix(
            id = "preset_gewitternacht", name = "Gewitternacht", icon = "storm",
            description = "Echter Gewitterregen, Donner rundherum",
            volumes = mapOf("rain_storm" to 0.7f, "rain_roof" to 0.45f, "wind" to 0.22f),
            thunderOn = true, thunderLevel = 0.75f, thunderFrequency = 0.45f, thunderDistance = 0.45f, liveliness = 0.6f,
        ),
        Mix(
            id = "preset_fenster", name = "Am Fenster", icon = "window",
            description = "Regen an der Scheibe, Tropfen aus der Rinne",
            volumes = mapOf("rain_window" to 0.75f, "synth_drips" to 0.22f), indoor = 0.3f, liveliness = 0.4f,
        ),
        Mix(
            id = "preset_zelt", name = "Zelt im Wald", icon = "tent",
            description = "Trommeln auf der Plane, fernes Grollen",
            volumes = mapOf("rain_tent" to 0.65f, "rain_woods" to 0.5f, "wind" to 0.15f),
            thunderOn = true, thunderLevel = 0.5f, thunderFrequency = 0.2f, thunderDistance = 0.85f, liveliness = 0.55f,
        ),
        Mix(
            id = "preset_kamin", name = "Kamin & Regen", icon = "fire",
            description = "Drinnen am Feuer, draußen schüttet es",
            volumes = mapOf("rain_roof" to 0.65f, "rain_heavy" to 0.3f, "fireplace" to 0.6f),
            thunderOn = true, thunderLevel = 0.5f, thunderFrequency = 0.18f, thunderDistance = 0.8f,
            indoor = 0.75f, liveliness = 0.45f,
        ),
        Mix(
            id = "preset_sommergewitter", name = "Sommergewitter", icon = "bolt",
            description = "Platzregen und Donner ganz nah",
            volumes = mapOf("rain_heavy" to 0.65f, "rain_garden" to 0.5f),
            thunderOn = true, thunderLevel = 0.85f, thunderFrequency = 0.7f, thunderDistance = 0.22f, liveliness = 0.75f,
        ),
        Mix(
            id = "preset_dachboden", name = "Dachboden", icon = "home",
            description = "Tropfen direkt über dir",
            volumes = mapOf("rain_rooftop" to 0.75f, "rain_roof" to 0.35f), indoor = 0.2f, liveliness = 0.4f,
        ),
        Mix(
            id = "preset_tiefschlaf", name = "Tiefschlaf", icon = "moon",
            description = "Weicher Regen, wird zum Timer-Ende leiser und dunkler",
            volumes = mapOf("synth_rain" to 0.65f, "synth_pink" to 0.3f, "synth_brown" to 0.35f, "rain_roof" to 0.3f),
            liveliness = 0.15f, warmth = 0.25f, windDown = true,
        ),
        Mix(
            id = "preset_schirm", name = "Spaziergang", icon = "umbrella",
            description = "Unterm Schirm, ein Bach rauscht",
            volumes = mapOf("rain_umbrella" to 0.65f, "rain_garden" to 0.45f, "stream" to 0.25f), liveliness = 0.5f,
        ),
        Mix(
            id = "preset_grollen", name = "Fernes Grollen", icon = "cloud",
            description = "Leiser Regen, das Gewitter zieht vorbei",
            volumes = mapOf("rain_soft" to 0.6f, "synth_rain" to 0.4f),
            thunderOn = true, thunderLevel = 0.6f, thunderFrequency = 0.35f, thunderDistance = 0.6f, liveliness = 0.4f,
            stormPass = true,
        ),
        Mix(
            id = "preset_meer", name = "Regen am Meer", icon = "sea",
            description = "Wellen, Regen, ein ferner Leuchtturm",
            volumes = mapOf("rain_coast" to 0.65f, "waves" to 0.45f, "wind" to 0.12f), liveliness = 0.5f,
        ),
        Mix(
            id = "preset_sommernacht", name = "Sommernacht", icon = "night",
            description = "Der Regen lässt nach, die Grillen kommen",
            volumes = mapOf("rain_soft" to 0.45f, "rain_leaves" to 0.3f, "crickets" to 0.4f), liveliness = 0.3f,
        ),
        Mix(
            id = "preset_dachfenster", name = "Unterm Dachfenster", icon = "window",
            description = "Im warmen Bett, der Regen trommelt aufs Fenster über dir",
            volumes = mapOf("rain_skylight" to 0.75f, "rain_roof" to 0.25f), indoor = 0.1f, liveliness = 0.35f,
        ),
        Mix(
            id = "preset_regenwald", name = "Grüner Regen", icon = "tent",
            description = "Feiner Regen auf großen Blättern, tief im Wald",
            volumes = mapOf("rain_forest" to 0.7f, "rain_woods" to 0.45f, "synth_drips" to 0.12f), liveliness = 0.4f,
        ),
        Mix(
            id = "preset_hafen", name = "Sicherer Hafen", icon = "harbor",
            description = "Für unruhige Gedanken: gleichmäßig, ohne Überraschungen",
            volumes = mapOf("synth_rain" to 0.6f, "synth_pink" to 0.35f, "rain_roof" to 0.4f),
            liveliness = 0.08f, warmth = 0.35f, gentle = true,
        ),
    )

    /** Calm rain for the breathing exercise. */
    val breath = Mix(
        id = "preset_atem", name = "Atem-Regen", icon = "breath",
        description = "Der Regen atmet mit dir",
        volumes = mapOf("rain_roof" to 0.6f, "synth_rain" to 0.35f), liveliness = 0f, warmth = 0.2f, gentle = true,
    )

    /** The sounds offered for the breathing exercise (index = Settings.breathSound; 3 = the listener's own mix). */
    val breathSounds = listOf(
        Mix(
            id = "preset_atem_pad", name = "Klangteppich", icon = "breath",
            description = "Ein warmer Akkord, der mit dir atmet",
            volumes = mapOf("synth_pad" to 0.7f), liveliness = 0f,
        ),
        Mix(
            id = "preset_atem_sea", name = "Meer", icon = "breath",
            description = "Wellen, die mit dir atmen",
            volumes = mapOf("waves" to 0.6f), liveliness = 0f,
        ),
        Mix(
            id = "preset_atem_rain", name = "Leiser Regen", icon = "breath",
            description = "Gleichmäßiger, ruhiger Regen",
            volumes = mapOf("rain_heavy" to 0.6f), liveliness = 0f,
        ),
    )

    val default = all.first()
}
