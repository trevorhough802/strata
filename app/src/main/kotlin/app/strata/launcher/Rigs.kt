package app.strata.launcher

/** Starting points offered on first run and in Studio. Values are encoded preference overrides. */
data class Rig(val name: String, val desc: String, val prefs: Map<String, String>)

object Rigs {
    val all = listOf(
        Rig("Strata", "Instrument look, dense grid, everything within reach", emptyMap()),
        Rig(
            "Orchard", "iOS habits: app library, auto-arrange, split pull-down, jiggle", mapOf(
                "home.cols" to "4", "home.rows" to "6", "home.arrange" to "true", "home.library" to "true",
                "dock.count" to "4", "dock.radius" to "36", "dock.alpha" to "45", "g.split" to "true",
                "theme.palette" to "Azurite", "theme.hairlines" to "false", "theme.font" to "Nunito", "theme.corner" to "28",
                "g.up" to """{"id":"drawer"}""", "drawer.style" to "Library", "badge.pos" to "Top right", "home.marginH" to "18",
                "folder.full" to "true", "icons.size" to "108",
            ),
        ),
        Rig(
            "Robot", "Stock Android habits: circles, themed icons, bottom search", mapOf(
                "theme.palette" to "Wallpaper", "theme.mode" to "System", "icons.shape" to "Circle", "icons.style" to "Themed", "dock.style" to "None",
                "dock.search" to "Below dock", "home.indicator" to "Line", "theme.hairlines" to "false", "theme.corner" to "28",
                "g.down" to """{"id":"notifications"}""", "badge.style" to "Dot", "folder.preview" to "Grid 2x2", "home.rows" to "6",
                "drawer.headers" to "false",
            ),
        ),
        Rig(
            "Slate", "No icons, just names. For fewer reasons to pick up the phone", mapOf(
                "icons.style" to "Text only", "theme.palette" to "Basalt", "theme.black" to "true", "home.cols" to "2", "home.rows" to "9",
                "dock.on" to "false", "drawer.style" to "List", "badge.style" to "Dot", "home.dim" to "85", "labels.size" to "17",
                "drawer.headers" to "false", "home.indicator" to "None", "home.pill" to "false",
            ),
        ),
        Rig(
            "Schematic", "Wireframe icons on a blueprint, monospaced throughout", mapOf(
                "icons.style" to "Wireframe", "icons.shape" to "Rounded", "theme.palette" to "Azurite", "theme.font" to "JetBrains Mono",
                "theme.corner" to "4", "dock.style" to "Line", "home.indicator" to "Numerals", "labels.size" to "10",
                "folder.preview" to "Line", "home.transition" to "Depth",
            ),
        ),
        Rig(
            "Dense", "Eight by ten, small icons, no labels", mapOf(
                "home.cols" to "8", "home.rows" to "10", "icons.size" to "85", "labels.home" to "false", "dock.count" to "8", "drawer.cols" to "7",
                "home.marginH" to "6", "theme.palette" to "Verdigris", "icons.shape" to "Circle",
            ),
        ),
    )
}
