package id.yonbox.app.domain

/**
 * Per-game native maximum FPS capability detector.
 * Prevents applying 90/120 FPS targets to games whose engine caps at 60 FPS.
 */
object GameFpsCatalog {

    data class FpsCapability(
        val maxSupportedFps: Int,
        val isVerified: Boolean
    )

    private val KNOWN_120_FPS_HINTS = listOf(
        "com.mobile.legends",
        "com.tencent.ig",
        "com.pubg.imobile",
        "com.pubg.krmobile",
        "com.rekoo.pubgm",
        "com.vng.pubgmobile",
        "com.activision.callofduty",
        "com.garena.game.codm",
        "com.garena.game.df",
        "com.supercell.clashofclans",
        "com.supercell.clashroyale",
        "com.supercell.brawlstars",
        "com.mojang.minecraftpe",
        "com.riotgames.league.wildrift",
        "com.levelinfinite.sgameglobal",
        "com.dts.freefiremax",
        "com.dts.freefireth",
        "com.proximabeta.mf.uamo",
        "com.netease.newspike",
        "com.axlebolt.standoff2",
        "io.anuke.mindustry",
        "com.game.silksong",
        "com.winlator",
        "com.xiaoji.egggame"
    )

    private val KNOWN_90_FPS_HINTS = listOf(
        "com.roblox.client",
        "com.epicgames.fortnite",
        "com.carxtech",
        "com.ea.gp.fifamobile"
    )

    private val KNOWN_60_FPS_HINTS = listOf(
        "jp.konami.pesam",
        "com.mihoyo.genshinimpact",
        "com.hoyoverse.hkrpgoversea",
        "com.hoyoverse.nap",
        "com.kurogame.wutheringwaves",
        "com.miniclip.eightballpool",
        "com.chess",
        "com.martinmagni.mekorama",
        "com.shatteredpixel.shatteredpixeldungeon",
        "com.onetmatch3.game",
        "com.ht93studio.animalconnect",
        "id.petkingdom6.fire",
        "com.king.candycrushsaga",
        "com.nianticlabs.pokemongo",
        "com.innersloth.spacemafia"
    )

    fun detectMaxFps(
        packageName: String,
        deviceMaxHz: Int,
        gameManagerReportedFps: Int? = null
    ): FpsCapability {
        val pkg = packageName.lowercase()
        val rawCap = when {
            KNOWN_60_FPS_HINTS.any { pkg.startsWith(it) || pkg == it } -> FpsCapability(60, true)
            KNOWN_120_FPS_HINTS.any { pkg.startsWith(it) || pkg == it } -> FpsCapability(120, true)
            KNOWN_90_FPS_HINTS.any { pkg.startsWith(it) || pkg == it } -> FpsCapability(90, true)
            gameManagerReportedFps != null && gameManagerReportedFps in 30..144 -> FpsCapability(gameManagerReportedFps, true)
            else -> FpsCapability(60, false)
        }
        val clamped = minOf(rawCap.maxSupportedFps, deviceMaxHz.coerceAtLeast(60))
        return rawCap.copy(maxSupportedFps = clamped)
    }

    /**
     * Parses `dumpsys game` output to extract any per-package configured FPS hints.
     */
    fun parseGameManagerFpsHints(dumpsysOutput: String): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        val regex = Regex("""\[Name:([a-zA-Z0-9._]+)\s+Modes:\s*\{[^}]*Fps:(\d+)""")
        regex.findAll(dumpsysOutput).forEach { match ->
            val pkg = match.groupValues[1]
            val fps = match.groupValues[2].toIntOrNull()
            if (fps != null && fps in 30..144) {
                map[pkg] = fps
            }
        }
        return map
    }
}
