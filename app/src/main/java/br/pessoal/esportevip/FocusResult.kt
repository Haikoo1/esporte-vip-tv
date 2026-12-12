package br.pessoal.esportevip

/** Resposta do script de foco. fx/fy são frações (0 a 1) da área visível. */
sealed class FocusResult {
    data class Tap(val fx: Float, val fy: Float) : FocusResult()
    data class Iframe(val fx: Float, val fy: Float) : FocusResult()
    object Moved : FocusResult()
    object None : FocusResult()
}

fun parseFocusResult(raw: String?): FocusResult {
    val parts = raw?.trim('"')?.split(':') ?: return FocusResult.None
    if (parts[0] == "moved") return FocusResult.Moved
    val fx = parts.getOrNull(1)?.toFloatOrNull() ?: return FocusResult.None
    val fy = parts.getOrNull(2)?.toFloatOrNull() ?: return FocusResult.None
    return when (parts[0]) {
        "tap" -> FocusResult.Tap(fx, fy)
        "iframe" -> FocusResult.Iframe(fx, fy)
        else -> FocusResult.None
    }
}
