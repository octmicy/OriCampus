package cn.edu.xyc.campus.data.map

import java.text.Normalizer

object CampusPlaces {
    const val SCHOOL = "新余学院"
    val categories = listOf("教学楼", "图书馆", "食堂", "宿舍", "快递", "校门")

    // 高德底图中的校内地点标记（GCJ-02）。仅代表地标，不能当作楼门坐标。
    data class Landmark(val name: String, val lat: Double, val lon: Double)
    val points = listOf(
        Landmark("图书馆", 27.860507, 114.995547),
        Landmark("第一实验楼", 27.855116, 114.997151),
        Landmark("第二实验楼", 27.858780, 114.992623),
        Landmark("第一食堂", 27.859112, 114.998910),
        Landmark("菜鸟驿站", 27.859681, 114.998991),
        Landmark("南门", 27.853994, 114.995643),
        Landmark("大学生创新实践中心", 27.855673, 114.996657),
    )

    fun landmarks(term: String) = when (val key = term.trim().removePrefix(SCHOOL).trim()) {
        "" -> points
        "校门" -> points.filter { it.name.endsWith("门") }
        else -> points.filter { matches(key, it.name) }
    }

    fun canEmbed(configured: Boolean, consent: Boolean) = configured && consent

    fun nearbyKeyword(text: String) = when (val name = query(text).removePrefix(SCHOOL).trim()) {
        "校门" -> "新余学院门"
        "教学楼" -> "教学楼|实验楼"
        "食堂" -> "食堂|餐厅"
        "宿舍" -> "宿舍|学生公寓"
        "快递" -> "快递|菜鸟驿站"
        else -> name
    }

    fun matches(term: String, title: String): Boolean {
        if (term in categories && ("停车场" in title || "公交站" in title)) return false
        if (!title.contains(SCHOOL) && otherSchool.containsMatchIn(title) && points.none { it.name == title }) return false
        if (term == "校门") return title.contains(SCHOOL) && title.contains("门")
        val compact = title.replace(separator, "")
        return nearbyKeyword(term).split('|').any { compact.contains(it.replace(separator, ""), ignoreCase = true) }
    }

    private val otherSchool = Regex("学院|大学|中学|[一二三四五六七八九十]中|小学")
    private val separator = Regex("[-·()（）\\s]")

    fun query(text: String): String {
        val term = text.trim().removePrefix(SCHOOL).trim()
        return when (term) {
            "" -> SCHOOL
            "主楼" -> "$SCHOOL 主教学楼"
            else -> "$SCHOOL $term"
        }
    }

    // 只识别楼栋部分，用户自定义的任意教室文本不自动送往搜索服务。
    private val buildingName = Regex(
        """^([一-龥A-Z0-9]+?(?:楼|馆|中心|体育场|运动场)(?:[A-Z]座)?|主附东|附东|附西)(?:[- ]?[A-Z]?\d+[A-Z]?(?:室)?)?$"""
    )

    fun building(building: String, room: String): String? =
        listOf(building, room).firstNotNullOfOrNull {
            val name = Normalizer.normalize(it.trim(), Normalizer.Form.NFKC).uppercase().replace(" ", "")
            val match = buildingName.matchEntire(name)?.groupValues?.get(1)
            if (match == "主楼") "主教学楼" else match
        }
}
