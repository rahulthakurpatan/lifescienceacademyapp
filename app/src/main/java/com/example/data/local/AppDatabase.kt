package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Database(
    entities = [UnitEntity::class, SubunitEntity::class, ChapterEntity::class],
    version = 1,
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
    suspend fun ensureHydrated() = withContext(Dispatchers.IO) {
        if (dao.getUnitCount() > 0) return@withContext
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

                        val htmlContent = readAssetHtmlOrFallback(
                            assetPath = assetPath,
                            unitCode = unitCode,
                            unitTitle = unitTitle,
                            subunitCode = subunitCode,
                            subunitTitle = subunitTitle,
                            chapterTitle = title,
                            summary = summary,
                            weightage = weightage
                        )
                        val plainText = HtmlTextExtractor.toPlainText(htmlContent)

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

            dao.insertUnits(units)
            dao.insertSubunits(subunits)
            dao.insertChapters(chapters)
        } catch (e: Exception) {
            Log.e("BundledNotesHydrator", "Failed to hydrate bundled notes", e)
        }
    }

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
                <p>This node belongs to <strong>Subunit $subunitCode — $subunitTitle</strong> under the CSIR-UGC NET and All State SET Life Sciences curriculum. All content in this module is indexed locally for zero-latency offline revision.</p>
                <h2>High-Yield Exam Focus Points</h2>
                <ul>
                  <li><strong>Conceptual Mastery:</strong> Focus on quantitative mechanisms, experimental controls, and pathway regulation highlighted in Part C analytical questions.</li>
                  <li><strong>Comparative Recall:</strong> Build rapid comparison tables across prokaryotic vs. eukaryotic systems and wild-type vs. mutant phenotypes for Part B speed.</li>
                  <li><strong>State SET Alignment:</strong> Review standard definitions, historical milestones, and direct biochemical/physiological constants frequently tested across MH-SET, GSET, WB-SET, K-SET, and TN-SET.</li>
                </ul>
                <div class="callout">
                  <strong>Native Offline Bundle Ready:</strong> Drop your custom HTML chapter file into <code>assets/notes/</code> or run the optional one-time site sync from Profile &rarr; Content Source to replace this monograph with your custom repository page permanently offline.
                </div>
              </article>
            </body>
            </html>
        """.trimIndent()
    }
}
