package com.gglai.android.xiaoben;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * 年级抽象：年级 -> 学期 -> 学科。
 * 后续新增九年级/高中，只在这里登记即可；内容按 term（如「七年级上册」）挂载在 seed 里。
 * 教材版本仍由 Edition/Profile 管理：七年级目前只有人教版。
 */
public class Grade {

    public static final String G7 = "七年级";
    public static final String G8 = "八年级";
    public static final String G9 = "九年级";

    /** 已开放内容的年级（顺序用于设置页选择器） */
    public static final String[] ALL = {G7, G8, G9};

    /** 后续会开、但当前还没有内容的年级 */
    public static final String[] NOT_READY = {G9};

    private static final String[] TERMS_7 = {"七年级上册", "七年级下册"};
    private static final String[] TERMS_8 = {"八年级上册", "八年级下册"};
    private static final String[] TERMS_9 = {"九年级上册", "九年级下册"};

    private static final String[] SUBJECTS_7 = {"语文", "数学", "英语", "生物", "历史", "地理", "道德与法治"};
    private static final String[] SUBJECTS_8 = {"数学", "物理", "语文", "英语", "生物", "历史", "地理", "道德与法治"};

    public static String normalize(String grade) {
        if (grade == null) return G8;
        String g = grade.trim();
        if (g.contains("七") || g.contains("初一") || g.contains("7")) return G7;
        if (g.contains("九") || g.contains("初三") || g.contains("9")) return G9;
        if (g.contains("八") || g.contains("初二") || g.contains("8")) return G8;
        return G8;
    }

    public static String current(Context c) {
        return normalize(Profile.grade(c));
    }

    public static String[] terms(String grade) {
        String g = normalize(grade);
        if (G7.equals(g)) return TERMS_7;
        if (G9.equals(g)) return TERMS_9;
        return TERMS_8;
    }

    public static String[] terms(Context c) {
        return terms(current(c));
    }

    public static String termOf(String grade) {
        return terms(grade)[0];
    }

    public static boolean hasContent(String grade) {
        for (String t : terms(grade)) {
            for (Knowledge k : Knowledge.ALL) if (t.equals(k.term)) return true;
        }
        return false;
    }

    public static String[] subjects(String grade) {
        return G7.equals(normalize(grade)) ? SUBJECTS_7 : SUBJECTS_8;
    }

    public static String[] subjects(Context c) {
        return subjects(current(c));
    }

    /** 某年级某学科当前可用的教材版本；七年级只有人教版。 */
    public static String[] editions(String grade, String subject) {
        if (!G7.equals(normalize(grade))) return Edition.editions(subject);
        return new String[]{Edition.RJ};
    }

    /** 切换年级时同步班级里的年级前缀（「八年级 3 班」→「七年级 3 班」），保留班号。 */
    public static void set(Context c, String grade) {
        String g = normalize(grade);
        String old = normalize(Profile.grade(c));
        Profile.set(c, "grade", g);
        if (g.equals(old)) return;
        String cls = Profile.get(c, "class", "");
        if (cls == null || cls.length() == 0) cls = old + " 3 班";
        String tail = cls;
        for (String x : ALL) {
            if (tail.startsWith(x)) {
                tail = tail.substring(x.length()).trim();
                break;
            }
        }
        if (tail.length() == 0) tail = "3 班";
        Profile.set(c, "class", g + " " + tail);
        // 教材版本回落到该年级可用版本（七年级只有人教版）
        for (String s : subjects(g)) {
            if (!Profile.edition(c, s).equals(Edition.RJ) && editions(g, s).length == 1) {
                Profile.setEdition(c, s, Edition.RJ);
            }
        }
    }

    /** 某年级可用学科里是否有这个学科（首页/错题本筛选用） */
    public static boolean hasSubject(String grade, String subject) {
        for (String s : subjects(grade)) if (s.equals(subject)) return true;
        return false;
    }

    public static List<String> subjectList(Context c) {
        List<String> r = new ArrayList<String>();
        for (String s : subjects(c)) r.add(s);
        return r;
    }

    public static boolean isTermOf(String term, String grade) {
        for (String t : terms(grade)) if (t.equals(term)) return true;
        return false;
    }

    /** 从任意 term 反推年级，未知返回 "" */
    public static String gradeOfTerm(String term) {
        if (term == null) return "";
        if (term.startsWith(G7)) return G7;
        if (term.startsWith(G8)) return G8;
        if (term.startsWith(G9)) return G9;
        return "";
    }
}
