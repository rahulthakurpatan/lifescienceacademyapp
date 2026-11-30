package com.example.data.sync

import com.example.data.local.HtmlTextExtractor
import com.example.data.local.SyllabusDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SiteSyncResult(
    val attemptedCount: Int,
    val syncedCount: Int,
    val message: String
)

class HtmlSiteSyncRepository(
    private val dao: SyllabusDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Optional one-time pull from a live GitHub Pages URL (e.g. before making the repo private).
     * Stores fetched HTML permanently inside the local Room database so runtime offline study
     * never depends on GitHub again.
     */
    suspend fun syncFromGithubPages(baseUrl: String, onlyFreeUnit: Boolean): SiteSyncResult =
        withContext(Dispatchers.IO) {
            val normalizedBase = baseUrl.trim().let { raw ->
                if (raw.endsWith("/")) raw else "$raw/"
            }
            if (!normalizedBase.startsWith("https://")) {
                return@withContext SiteSyncResult(
                    attemptedCount = 0,
                    syncedCount = 0,
                    message = "Please enter a valid HTTPS GitHub Pages URL."
                )
            }

            val targets = dao.getAllChaptersSnapshot()
                .filter { chapter ->
                    chapter.remoteRelativePath.isNotBlank() &&
                        (!onlyFreeUnit || chapter.unitId == 1)
                }

            var synced = 0
            val now = System.currentTimeMillis()
            for (chapter in targets) {
                val url = normalizedBase + chapter.remoteRelativePath.trimStart('/')
                try {
                    val request = Request.Builder().url(url).get().build()
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string().orEmpty()
                            if (body.length > 80) {
                                val sanitized = ReaderHtmlStyler.extractPrimaryArticle(body)
                                val plain = HtmlTextExtractor.toPlainText(sanitized)
                                dao.updateChapterContent(
                                    chapterId = chapter.chapterId,
                                    htmlContent = sanitized,
                                    plainText = plain,
                                    syncedFromRemote = true,
                                    updatedAt = now
                                )
                                synced++
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Preserve existing native bundled chapter if remote page is absent or repo is private.
                }
            }

            val summaryMsg = if (synced > 0) {
                "Imported $synced of ${targets.size} pages into permanent offline storage."
            } else {
                "No matching remote pages found at $normalizedBase — bundled offline notes remain intact."
            }
            SiteSyncResult(
                attemptedCount = targets.size,
                syncedCount = synced,
                message = summaryMsg
            )
        }
}

object ReaderHtmlStyler {
    private val SCRIPT_REGEX = Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE)
    private val CHROME_REGEX = Regex("<(nav|header|footer)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val BODY_REGEX = Regex("<body[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE)

    fun extractPrimaryArticle(rawHtml: String): String {
        val noScripts = SCRIPT_REGEX.replace(rawHtml, "")
        val bodyContent = BODY_REGEX.find(noScripts)?.groupValues?.getOrNull(1) ?: noScripts
        return CHROME_REGEX.replace(bodyContent, "").trim()
    }

    fun wrapWithTheme(
        rawHtml: String,
        isDark: Boolean,
        fontScalePercent: Int
    ): String {
        val contentBody = extractPrimaryArticle(rawHtml)
        val scale = fontScalePercent.coerceIn(85, 140)
        val bg = if (isDark) "#101311" else "#FAF6EE"
        val surface = if (isDark) "#1A1F1C" else "#FFFDF8"
        val ink = if (isDark) "#F4F0E8" else "#1C1B18"
        val muted = if (isDark) "#B6B1A6" else "#5A554C"
        val primary = if (isDark) "#7AD3A8" else "#1F4D3D"
        val accent = if (isDark) "#F2A359" else "#B85D19"
        val border = if (isDark) "#2E3731" else "#DED5C3"
        val calloutBg = if (isDark) "#1B2822" else "#EEF5F0"

        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=2.0" />
              <style>
                :root { color-scheme: ${if (isDark) "dark" else "light"}; }
                * { box-sizing: border-box; }
                html, body {
                  margin: 0;
                  padding: 0;
                  background-color: $bg;
                  color: $ink;
                  font-family: -apple-system, 'Segoe UI', Roboto, sans-serif;
                  font-size: ${scale}%;
                  line-height: 1.72;
                  -webkit-font-smoothing: antialiased;
                }
                .lsa-wrapper {
                  max-width: 720px;
                  margin: 0 auto;
                  padding: 16px 20px 88px 20px;
                }
                .eyebrow {
                  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                  font-size: 0.72rem;
                  letter-spacing: 0.08em;
                  color: $accent;
                  text-transform: uppercase;
                  margin: 0 0 8px 0;
                  font-weight: 600;
                }
                h1, h2, h3 {
                  font-family: Georgia, 'Times New Roman', serif;
                  color: $primary;
                  line-height: 1.28;
                }
                h1 {
                  font-size: 1.65rem;
                  margin: 0 0 12px 0;
                }
                h2 {
                  font-size: 1.22rem;
                  margin: 26px 0 10px 0;
                  padding-bottom: 6px;
                  border-bottom: 1px solid $border;
                }
                h3 { font-size: 1.05rem; margin: 18px 0 8px 0; }
                p { margin: 0 0 14px 0; }
                p.lead {
                  font-size: 1.04rem;
                  color: $muted;
                  border-left: 3px solid $accent;
                  padding-left: 14px;
                  margin-bottom: 20px;
                }
                ul, ol { padding-left: 20px; margin: 0 0 16px 0; }
                li { margin-bottom: 8px; }
                strong { color: $ink; font-weight: 600; }
                table {
                  width: 100%;
                  border-collapse: collapse;
                  margin: 18px 0;
                  font-size: 0.88rem;
                  background: $surface;
                  border: 1px solid $border;
                  border-radius: 10px;
                  overflow: hidden;
                  display: block;
                  overflow-x: auto;
                }
                th, td {
                  text-align: left;
                  padding: 10px 12px;
                  border-bottom: 1px solid $border;
                }
                th {
                  background: $calloutBg;
                  color: $primary;
                  font-weight: 600;
                }
                pre, code {
                  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                  font-size: 0.88rem;
                }
                pre {
                  background: $surface;
                  border: 1px solid $border;
                  border-left: 4px solid $primary;
                  border-radius: 10px;
                  padding: 12px 14px;
                  overflow-x: auto;
                  margin: 16px 0;
                  color: $primary;
                }
                code {
                  background: $calloutBg;
                  padding: 2px 5px;
                  border-radius: 4px;
                }
                .callout {
                  background: $calloutBg;
                  border: 1px solid $border;
                  border-left: 4px solid $accent;
                  border-radius: 12px;
                  padding: 14px 16px;
                  margin: 20px 0;
                  font-size: 0.94rem;
                }
                img, svg {
                  max-width: 100%;
                  height: auto;
                  border-radius: 8px;
                }
              </style>
            </head>
            <body>
              <div class="lsa-wrapper">
                $contentBody
              </div>
            </body>
            </html>
        """.trimIndent()
    }
}
