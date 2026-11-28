package com.gglai.android.xiaoben;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DataTest {
    @Before public void up() { Support.loadSeed(); }

    @Test public void subjects() {
        assertEquals(8, Knowledge.SUBJECTS.length);
        for (String s : Knowledge.SUBJECTS) {
            assertFalse(s, Knowledge.bySubject(s).isEmpty());
        }
    }

    @Test public void everyChapterHasNameAndSubject() {
        for (String ck : ChapterBank.keys()) {
            assertFalse("ck=" + ck, ChapterBank.subjectOf(ck).isEmpty());
            assertFalse("ck=" + ck, ChapterBank.chapterName(ck).isEmpty());
            assertTrue("ck=" + ck, ChapterBank.forChapter(ck, 12).size() > 0);
        }
    }

    @Test public void fiveFigureQuestions_withExistingPng() throws Exception {
        String txt = new String(Files.readAllBytes(Paths.get("../../data/seed.json")), StandardCharsets.UTF_8);
        JSONArray qs = new JSONObject(txt).getJSONArray("questions");
        int n = 0;
        for (int i = 0; i < qs.length(); i++) {
            JSONObject q = qs.getJSONObject(i);
            String img = q.optString("image", "");
            if (img.length() == 0) continue;
            n++;
            assertEquals("数学", q.optString("subject"));
            assertTrue("图片缺失：" + img, new File("../../app/src/main/assets/" + img).exists());
        }
        assertEquals(5, n);
        int inTest = 0;
        for (Data.Q q : ChapterBank.forChapter("cm12", 12)) {
            if (q.image != null && q.image.length() > 0) inTest++;
        }
        assertEquals("章节测试应包含全部图形题", 5, inTest);
    }

    @Test public void knowledgeCount() {
        assertEquals(297, Knowledge.ALL.size());
        assertEquals(259, Knowledge.bySubject("数学").size() + Knowledge.bySubject("物理").size()
                + Knowledge.bySubject("语文").size() + Knowledge.bySubject("英语").size()
                + Knowledge.bySubject("生物").size() + Knowledge.bySubject("历史").size()
                + Knowledge.bySubject("地理").size() + Knowledge.bySubject("道德与法治").size());
        assertEquals(26, Knowledge.bySubject("数学", "北师大版").size());
        assertEquals(12, Knowledge.bySubject("英语", "沪教版").size());
    }

    @Test public void gradeSevenContent() {
        assertEquals(70, Knowledge.countForGrade("七年级"));
        assertEquals(70, ChapterBank.countForGrade("七年级"));
        assertEquals("七年级上册", ChapterBank.termOf("g7m11"));
        assertEquals("七年级上册", ChapterBank.termOf("g7c11"));
        assertEquals("g7m11", ChapterBank.keyOf("数学", "七年级上册", Textbook.chapterOf("g7m11")));
        assertEquals("有理数与数轴", ChapterBank.chapterName("g7m11"));
        assertEquals(1, ChapterBank.countOf("g7m11"));
        assertEquals(2, Grade.terms("七年级").length);
        assertEquals("七年级上册", Grade.termOf("七年级"));
        assertEquals(7, Grade.subjects("七年级").length);
        assertEquals("人教版", Grade.editions("七年级", "数学")[0]);
    }

    @Test public void bsdChaptersFromSeed() {
        assertEquals(7, Textbook.planCount("数学", "八年级上册", "北师大版"));
        assertEquals(6, Textbook.planCount("数学", "八年级下册", "北师大版"));
        assertEquals(7, Textbook.filledChapters("数学", "八年级上册", "北师大版"));
        assertEquals(6, Textbook.filledChapters("数学", "八年级下册", "北师大版"));
        assertTrue(ChapterBank.forChapter("bm11", 12).size() >= 6);
        assertFalse(Bank.forKidFill("bs1a", 10).isEmpty());
        assertFalse(Bank.forKidFill("bs13b", 10).isEmpty());
        assertEquals("北师大版", ChapterBank.editionOf("bm11"));
        assertTrue(ChapterBank.forChapter("bm26", 12).size() >= 6);
        assertEquals("@bm11", ChapterBank.forChapter("bm11", 12).get(0).kid);
    }

    @Test public void hjUnitsFromSeed() {
        assertEquals(6, Textbook.filledChapters("英语", "八年级上册", "沪教版"));
        assertEquals(6, Textbook.filledChapters("英语", "八年级下册", "沪教版"));
        assertTrue(ChapterBank.forChapter("he11", 12).size() >= 5);
        assertFalse(Bank.forKidFill("hu1", 10).isEmpty());
        assertEquals("沪教版", ChapterBank.editionOf("he11"));
        assertTrue(ChapterBank.forChapter("he26", 12).size() >= 5);
        assertEquals("@he11", ChapterBank.forChapter("he11", 12).get(0).kid);
    }
}
