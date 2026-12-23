package com.akash.agni.figure

/** ARGB colors of the athlete and the equipment. The defaults are the light theme. */
data class FigureColors(
    val sleeve: Int = 0xFFECE9F6.toInt(),
    val skin: Int = 0xFF8E5236.toInt(),
    val skinFar: Int = 0xFF74412B.toInt(),
    val hair: Int = 0xFF17112E.toInt(),
    val ear: Int = 0xFF7A4530.toInt(),
    val tee: Int = 0xFFFFFFFF.toInt(),
    val teeFar: Int = 0xFFD9D6E6.toInt(),
    val short: Int = 0xFF3B2FB5.toInt(),
    val shortFar: Int = 0xFF2A2187.toInt(),
    val sock: Int = 0xFFFFFFFF.toInt(),
    val sockFar: Int = 0xFFCFCBE0.toInt(),
    val shoe: Int = 0xFFF0432A.toInt(),
    val shoeFar: Int = 0xFFB52C18.toInt(),
    val sole: Int = 0xFFFFFFFF.toInt(),
    val soleFar: Int = 0xFFD9D6E6.toInt(),
    val dbBar: Int = 0xFF8C88A8.toInt(),
    val dbPlates: Int = 0xFF1C1646.toInt(),
    val dbCaps: Int = 0xFF3A3470.toInt(),
    val pad: Int = 0xFF1C1646.toInt(),
    val metal: Int = 0xFF8C88A8.toInt(),
    val box: Int = 0xFF4A4470.toInt(),
    val mat: Int = 0xFF3A3470.toInt(),
    val cable: Int = 0xFF1C1646.toInt(),
    val band: Int = 0xFF2BA3A0.toInt(),
) {
    fun argb(role: Role): Int = when (role) {
        Role.SKIN -> skin
        Role.SKIN_FAR -> skinFar
        Role.HAIR -> hair
        Role.EAR -> ear
        Role.SLEEVE -> sleeve
        Role.TEE -> tee
        Role.TEE_FAR -> teeFar
        Role.SHORT -> short
        Role.SHORT_FAR -> shortFar
        Role.SOCK -> sock
        Role.SOCK_FAR -> sockFar
        Role.SHOE -> shoe
        Role.SHOE_FAR -> shoeFar
        Role.SOLE -> sole
        Role.SOLE_FAR -> soleFar
        Role.DB_BAR -> dbBar
        Role.DB_PLATES -> dbPlates
        Role.DB_CAPS -> dbCaps
        Role.PAD -> pad
        Role.METAL -> metal
        Role.BOX -> box
        Role.MAT -> mat
        Role.CABLE -> cable
        Role.BAND -> band
    }

    companion object {
        val Default = FigureColors()

        /** On the dark theme the dumbbells, hair and equipment are lighter, so they do not sink into the background. */
        val Dark = FigureColors(
            hair = 0xFF2B2352.toInt(),
            short = 0xFF2BA3A0.toInt(),
            shortFar = 0xFF1E8C8A.toInt(),
            dbPlates = 0xFF8F86C4.toInt(),
            dbCaps = 0xFFCFC6F2.toInt(),
            pad = 0xFF8F86C4.toInt(),
            metal = 0xFF6E6896.toInt(),
            box = 0xFF2E2760.toInt(),
            mat = 0xFF2E2760.toInt(),
            cable = 0xFFCFC6F2.toInt(),
        )

        /** Upper body days have a red background, so the shoes are marigold. */
        val Upper = FigureColors(shoe = 0xFFFFB21A.toInt(), shoeFar = 0xFFD98F00.toInt())
    }
}
