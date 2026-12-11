package echo.music.iad1tya.canvas

// This distribution does not include an Apple Music developer token.
object AppleMusicTokenProvider {
  suspend fun clearToken() = Unit
  suspend fun getToken(): String = ""
}
