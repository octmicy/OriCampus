package cn.edu.xyc.campus.walk.survey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class RoomNamesTest {
    private val main = SurveyPlace("a", "主楼A座", "教学", aliases = listOf("主教A"))
    private val science = SurveyPlace("d", "理科楼D座", "教学")
    private val lab = SurveyPlace("lab", "产教中心", "实验", listOf("产教"), listOf("第一实验室"))
    private val places = listOf(main, SurveyPlace("b", "主楼B座", "教学"), science, lab)

    @Test fun matchesWholeNamesAliasesAndLinkedRooms() {
        for (text in listOf("主楼A座", "主A", "主楼A", "主A305", "主Ａ－３０５", "主楼 · A305", "主教A305")) {
            assertSame(text, main, matchBuilding(text, places))
        }
        assertSame(science, matchBuilding("理D201", places))
        assertSame(science, matchBuilding("理科楼D座201", places))
        assertSame(lab, matchBuilding("产教", places))
        assertSame(lab, matchBuilding("第一实验室", places))
        assertNull(matchBuilding("主教A", listOf(main.copy(aliases = emptyList()))))
    }

    @Test fun rejectsUnqualifiedOrPartialTextAndUnknownWings() {
        val withNumber = places + lab.copy(id = "n", aliases = listOf("305"), rooms = listOf("201"))
        for (text in listOf("", "  ", "３０５", "201", "主楼", "主C305", "主AB305", "去主A305", "主A305旁", "第一实验室201")) {
            assertNull(text, matchBuilding(text, withNumber))
        }
        assertNull(matchBuilding("主B305", listOf(main)))
    }

    @Test fun keepsBuildingNumbersSeparateFromRoomNumbers() {
        val one = SurveyPlace("1", "1号楼", "教学", listOf("教学楼1"))
        val ten = SurveyPlace("10", "10号楼", "教学", listOf("教学楼10"))
        assertSame(ten, matchBuilding("10号楼305", listOf(one, ten)))
        assertSame(one, matchBuilding("教学楼1-305", listOf(one, ten)))
        assertNull(matchBuilding("教学楼10", listOf(one)))
        assertNull(matchBuilding("教学楼10305", listOf(one, ten)))
    }

    @Test fun ambiguousGroupsAliasesAndRoomsNeverPickTheFirstPlace() {
        val other = SurveyPlace("other", "实训楼", "实训", listOf("产教"), listOf("第一实验室"))
        for (text in listOf("产教", "产教305", "第一实验室")) {
            assertNull(matchBuilding(text, listOf(lab, other)))
            assertNull(matchBuilding(text, listOf(other, lab)))
        }
        assertNull(matchBuilding("主A305", places + other.copy(rooms = listOf("主A305"))))
    }

    @Test fun mergesOnlyQualifiedRoomsAcrossDaysAndTermInFirstSeenOrder() {
        val json = """{
            "days":[{"courses":[{"b":" 主楼 ","r":" A305 "},{"b":"理科楼D座","r":"201"}]}],
            "term":[{"courses":[{"r":"主Ａ－３０５"},{"b":"理科楼","r":"理科楼D座201"},
                {"b":"主楼A座","r":"A306"},{"b":"产教","r":"产教302"},{"r":"第一实验室"}]}]
        }"""
        assertEquals(listOf("主楼A305", "理科楼D座201", "主楼A座306", "产教302", "第一实验室"), cachedRoomNames(json))
    }

    @Test fun extractsOnlyCourseLocationStringsWithoutLeakingOtherFields() {
        val json = """{
            "r":"顶层", "courses":[{"r":"错层"}], "other":[{"courses":[{"r":"忽略"}]}],
            "term":[null,{"courses":[null,{}, {"r":null,"b":"主楼"},{"r":"  "},{"r":"３０５"},
                {"r":305,"b":"主楼"},{"r":"305","b":{"name":"忽略"}},{"r":["忽略"]},
                {"r":" 理D201 ","teacher":"教师占位","name":"姓名占位","studentId":"编号占位"}]}]
        }"""
        assertEquals(listOf("理D201"), cachedRoomNames(json))
    }

    @Test fun qualifiedWingAndBuildingOnlyRemainUsableWithoutFabricatingNames() {
        val json = """{"term":[{"courses":[{"b":"主A","r":""},{"b":"理科楼D座","r":"D312"},
            {"b":"主教学楼C座","r":"多媒体11"},{"b":"主B","r":"主B207教室"},{"r":"主A305"}]}]}"""
        assertEquals(listOf("主A", "理科楼D座312", "主教学楼C座多媒体11", "主B207教室", "主A305"), cachedRoomNames(json))
        assertSame(main, matchBuilding("主A305教室", places))
    }

    @Test fun twoDistinctBuildingsMayUseTheSameRoomName() {
        assertEquals(listOf("理C · 网络实验室", "理B · 网络实验室"), cachedRoomNames(
            """{"days":[{"courses":[{"b":"理C","r":"网络实验室"},{"b":"理B","r":"网络实验室"}]}]}"""))
    }

    @Test fun emptyOrMalformedCacheHasNoRooms() {
        for (json in listOf("", "{", "{}", """{"days":{},"term":[{"courses":false}]}""")) {
            assertEquals(emptyList<String>(), cachedRoomNames(json))
        }
    }
}
