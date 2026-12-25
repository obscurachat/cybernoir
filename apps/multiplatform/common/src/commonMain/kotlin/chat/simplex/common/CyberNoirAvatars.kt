package chat.simplex.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.PathParser

/** Cyber Noir: ready-made profile pictures, drawn in code. Original artwork, shapes on a 100 x 100 field. */
class CnAvatar(val dark: Long, val light: Long, val ink: Long, val shape: String)

val cyberNoirAvatars: List<CnAvatar> = listOf(
  CnAvatar(0xFF141A24, 0xFF2B3B55, 0xFFD7DEE8, "M62 24 A28 28 0 1 0 78 62 A22 22 0 1 1 62 24 Z"),
  CnAvatar(0xFF1B1420, 0xFF4A2A3F, 0xFFE3C9A8, "M14 78 L14 56 L26 56 L26 42 L38 42 L38 60 L46 60 L46 28 L52 20 L58 28 L58 52 L68 52 L68 38 L80 38 L80 62 L86 62 L86 78 Z"),
  CnAvatar(0xFF10201F, 0xFF1F4A46, 0xFFBFE3DA, "M12 50 Q50 14 88 50 Q50 86 12 50 Z M50 34 A16 16 0 1 0 50 66 A16 16 0 1 0 50 34 Z M50 43 A7 7 0 1 1 50 57 A7 7 0 1 1 50 43 Z"),
  CnAvatar(0xFF1A1A1D, 0xFF3A3A42, 0xFFC9CDD3, "M50 16 L78 42 L50 84 L22 42 Z M50 27 L34 42 L50 67 L66 42 Z"),
  CnAvatar(0xFF23180F, 0xFF5A3B1C, 0xFFF0D2A0, "M28 18 L72 18 L72 26 Q72 40 55 50 Q72 60 72 74 L72 82 L28 82 L28 74 Q28 60 45 50 Q28 40 28 26 Z"),
  CnAvatar(0xFF121C2B, 0xFF24507A, 0xFFDCE9F4, "M10 76 L36 34 L48 52 L60 28 L90 76 Z"),
  CnAvatar(0xFF211318, 0xFF6B2434, 0xFFF1C7C4, "M50 14 A36 36 0 1 0 50 86 A36 36 0 1 0 50 14 Z M50 24 A26 26 0 1 1 50 76 A26 26 0 1 1 50 24 Z M50 38 A12 12 0 1 0 50 62 A12 12 0 1 0 50 38 Z"),
  CnAvatar(0xFF171725, 0xFF3D3A78, 0xFFD9D6F5, "M58 12 L26 56 L47 56 L40 88 L74 42 L53 42 Z"),
  CnAvatar(0xFF1C1A17, 0xFF4B443A, 0xFFE8DFCF, "M34 30 Q50 20 66 30 L70 54 L30 54 Z M12 60 Q50 48 88 60 Q50 74 12 60 Z"),
  CnAvatar(0xFF0F1D16, 0xFF24573D, 0xFFCFEBD8, "M50 14 Q82 38 74 66 Q66 84 50 86 Q34 84 26 66 Q18 38 50 14 Z M48 34 L48 80 L52 80 L52 34 Z"),
  CnAvatar(0xFF1E1622, 0xFF59306B, 0xFFE9D3F2, "M14 42 Q32 34 50 44 Q68 34 86 42 Q86 66 68 66 Q56 66 50 56 Q44 66 32 66 Q14 66 14 42 Z M24 48 Q32 43 41 50 Q34 58 24 48 Z M76 48 Q68 43 59 50 Q66 58 76 48 Z"),
  CnAvatar(0xFF15191C, 0xFF31454F, 0xFFCFE0E6, "M36 22 A18 18 0 1 0 36 58 A18 18 0 1 0 36 22 Z M36 32 A8 8 0 1 1 36 48 A8 8 0 1 1 36 32 Z M50 44 L56 38 L88 70 L88 82 L78 82 L78 74 L70 74 L70 66 L62 66 Z")
)

fun CnAvatar.draw(size: Int = 256): ImageBitmap {
  val bitmap = ImageBitmap(size, size, ImageBitmapConfig.Argb8888, hasAlpha = false)
  val canvas = Canvas(bitmap)
  val s = size.toFloat()
  canvas.drawRect(Rect(0f, 0f, s, s), Paint().also {
    it.shader = LinearGradientShader(Offset.Zero, Offset(s, s), listOf(Color(light), Color(dark)))
  })
  val path = PathParser().parsePathString(shape).toPath()
  path.fillType = PathFillType.EvenOdd
  canvas.save()
  canvas.translate(s * 0.12f, s * 0.12f)
  canvas.scale(s * 0.0076f, s * 0.0076f)
  canvas.drawPath(path, Paint().also { it.color = Color(ink); it.isAntiAlias = true })
  canvas.restore()
  return bitmap
}
