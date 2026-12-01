package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [UnitEntity::class, SubunitEntity::class, ChapterEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun syllabusDao(): SyllabusDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "life_science_academy_offline.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object HtmlTextExtractor {
    private val SCRIPT_STYLE_REGEX = Regex("<(script|style)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val TAG_REGEX = Regex("<[^>]+>")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun toPlainText(html: String): String {
        val withoutScripts = SCRIPT_STYLE_REGEX.replace(html, " ")
        val withoutTags = TAG_REGEX.replace(withoutScripts, " ")
        return withoutTags
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&minus;", "-")
            .replace("&plusmn;", "±")
            .replace("&deg;", "°")
            .replace("&alpha;", "alpha")
            .replace("&beta;", "beta")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }
}

class BundledNotesHydrator(
    private val context: Context,
    private val dao: SyllabusDao
) {
    companion object { private val lock = Mutex() }
    suspend fun ensureHydrated() = withContext(Dispatchers.IO) { lock.withLock {
        try {
            val manifestText = context.assets.open("notes/manifest.json")
                .bufferedReader()
                .use { it.readText() }
            val root = JSONObject(manifestText)
            val unitsJson = root.getJSONArray("units")

            val units = mutableListOf<UnitEntity>()
            val subunits = mutableListOf<SubunitEntity>()
            val chapters = mutableListOf<ChapterEntity>()
            val now = System.currentTimeMillis()

            for (uIdx in 0 until unitsJson.length()) {
                val uObj = unitsJson.getJSONObject(uIdx)
                val unitId = uObj.getInt("unitId")
                val unitCode = uObj.getString("code")
                val unitTitle = uObj.getString("title")
                val shortTitle = uObj.getString("shortTitle")
                val weightage = uObj.getString("weightage")
                val isFree = uObj.getBoolean("isFree")

                units += UnitEntity(
                    unitId = unitId,
                    code = unitCode,
                    title = unitTitle,
                    shortTitle = shortTitle,
                    weightage = weightage,
                    isFree = isFree
                )

                val subunitsJson = uObj.getJSONArray("subunits")
                var chapterOrder = 0
                for (sIdx in 0 until subunitsJson.length()) {
                    val sObj = subunitsJson.getJSONObject(sIdx)
                    val subunitId = sObj.getString("subunitId")
                    val subunitCode = sObj.getString("code")
                    val subunitTitle = sObj.getString("title")

                    subunits += SubunitEntity(
                        subunitId = subunitId,
                        unitId = unitId,
                        code = subunitCode,
                        title = subunitTitle,
                        orderIndex = sIdx
                    )

                    val chaptersJson = sObj.getJSONArray("chapters")
                    for (cIdx in 0 until chaptersJson.length()) {
                        val cObj = chaptersJson.getJSONObject(cIdx)
                        val chapterId = cObj.getString("chapterId")
                        val title = cObj.getString("title")
                        val summary = cObj.getString("summary")
                        val estimatedMinutes = cObj.optInt("estimatedMinutes", 15)
                        val assetPath = cObj.optString("assetPath", "")
                        val remoteRelativePath = cObj.optString("remoteRelativePath", "")

                        val htmlContent = if (assetPath.isNotBlank()) "" else readAssetHtmlOrFallback(
                            assetPath = assetPath,
                            unitCode = unitCode,
                            unitTitle = unitTitle,
                            subunitCode = subunitCode,
                            subunitTitle = subunitTitle,
                            chapterTitle = title,
                            summary = summary,
                            weightage = weightage
                        )
                        val plainText = "$title $summary $chapterId"

                        chapters += ChapterEntity(
                            chapterId = chapterId,
                            unitId = unitId,
                            subunitId = subunitId,
                            unitCode = unitCode,
                            subunitCode = subunitCode,
                            subunitTitle = subunitTitle,
                            title = title,
                            summary = summary,
                            estimatedMinutes = estimatedMinutes,
                            assetPath = assetPath,
                            remoteRelativePath = remoteRelativePath,
                            htmlContent = htmlContent,
                            searchablePlainText = plainText,
                            orderIndex = chapterOrder++,
                            syncedFromRemote = false,
                            lastUpdatedEpochMs = now
                        )
                    }
                }
            }

            val stamp = java.security.MessageDigest.getInstance("SHA-256").digest(manifestText.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
            val state = context.getSharedPreferences("catalog_snapshot", Context.MODE_PRIVATE)
            check(units.isNotEmpty() && subunits.isNotEmpty() && chapters.isNotEmpty())
            if (state.getString("stamp", null) != stamp || dao.getUnitCount() != units.size || dao.getSubunitCount() != subunits.size || dao.getChapterCount() != chapters.size) {
                dao.replaceCatalog(units, subunits, chapters)
                state.edit().putString("stamp", stamp).apply()
            }
        } catch (e: Exception) {
            Log.e("BundledNotesHydrator", "Failed to hydrate bundled notes", e)
            throw e
        }
    } }

    private fun readAssetHtmlOrFallback(
        assetPath: String,
        unitCode: String,
        unitTitle: String,
        subunitCode: String,
        subunitTitle: String,
        chapterTitle: String,
        summary: String,
        weightage: String
    ): String {
        if (assetPath.isNotBlank()) {
            try {
                return context.assets.open(assetPath).bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                Log.w("BundledNotesHydrator", "Asset missing for $assetPath, using structured note", e)
            }
        }
        return buildStructuredMonographHtml(
            unitCode = unitCode,
            unitTitle = unitTitle,
            subunitCode = subunitCode,
            subunitTitle = subunitTitle,
            chapterTitle = chapterTitle,
            summary = summary,
            weightage = weightage
        )
    }

    private fun buildStructuredMonographHtml(
        unitCode: String,
        unitTitle: String,
        subunitCode: String,
        subunitTitle: String,
        chapterTitle: String,
        summary: String,
        weightage: String
    ): String {
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head><meta charset="UTF-8" /><title>$chapterTitle</title></head>
            <body>
              <article class="lsa-chapter">
                <p class="eyebrow">$unitCode · SUBUNIT $subunitCode · $weightage</p>
                <h1>$chapterTitle</h1>
                <p class="lead">$summary</p>
                <h2>Core Syllabus Scope ($unitTitle)</h2>
                <p>This node belongs to <strong>Subunit $subunitCode — $subunitTitle</strong> under the CSIR-UGC NET and All State SET Life Sciences curriculum. The chapter description is available offline. Full content is pending publication.</p>
                <div class="callout"><strong>Chapter not yet published.</strong> This is an approved syllabus node, not a completed textbook chapter. The full chapter will be included in a future Academy app update.</div>
              </article>
            </body>
            </html>
        """.trimIndent()
    }
}
