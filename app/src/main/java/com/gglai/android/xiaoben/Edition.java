package com.gglai.android.xiaoben;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 多教材版本支持：人教版之外的目录/章名/节号映射。
 * 知识点与题目本身走 seed（带 edition 字段），这里只负责「目录骨架」。
 */
public class Edition {

    public static final String RJ = "人教版";
    public static final String BSD = "北师大版";
    public static final String HJ = "沪教版";

    private static final Map<String, String[]> PLAN = new LinkedHashMap<String, String[]>();   // subj|ed|term
    private static final Map<String, String[][]> SEC = new LinkedHashMap<String, String[][]>(); // subj|ed|term
    private static final Map<String, String> CH = new LinkedHashMap<String, String>();          // kid -> 章名
    private static final Map<String, String> SECNO = new LinkedHashMap<String, String>();       // kid -> 节号
    private static final Map<String, String> SECTITLE = new LinkedHashMap<String, String>();    // subj|ed|term|节号 -> 节名

    public static String[] editions(String subject) {
        if ("数学".equals(subject)) return new String[]{RJ, BSD};
        if ("英语".equals(subject)) return new String[]{RJ, HJ};
        return new String[]{RJ};
    }

    public static boolean hasEdition(String subject) {
        return editions(subject).length > 1;
    }

    public static String[] plan(String subject, String term, String edition) {
        String[] a = PLAN.get(subject + "|" + edition + "|" + term);
        return a == null ? new String[0] : a;
    }

    public static List<String[]> sections(String subject, String term, String edition) {
        List<String[]> r = new ArrayList<String[]>();
        String[][] rows = SEC.get(subject + "|" + edition + "|" + term);
        if (rows != null) for (String[] x : rows) r.add(x);
        return r;
    }

    public static String chapterOf(String kid) {
        return CH.get(kid);
    }

    public static String sectionNo(String kid) {
        return SECNO.get(kid);
    }

    public static String sectionTitle(String subject, String term, String edition, String no) {
        String t = SECTITLE.get(subject + "|" + edition + "|" + term + "|" + no);
        return t == null ? "" : t;
    }

    // ---- 注册助手 ----
    private static void put(String subject, String term, String edition, String[] chapters) {
        PLAN.put(subject + "|" + edition + "|" + term, chapters);
    }

    private static void sec(String subject, String term, String edition, String chapter, String no, String title) {
        String key = subject + "|" + edition + "|" + term;
        String[][] old = SEC.get(key);
        int n = old == null ? 0 : old.length;
        String[][] nw = new String[n + 1][];
        for (int i = 0; i < n; i++) nw[i] = old[i];
        nw[n] = new String[]{chapter, no, title};
        SEC.put(key, nw);
        SECTITLE.put(key + "|" + no, title);
    }

    static {
        // ============ 数学 · 北师大版（2024 新教材） ============
        String[] bm8a = {"第一章 勾股定理", "第二章 实数", "第三章 位置与坐标",
                "第四章 一次函数", "第五章 二元一次方程组", "第六章 数据的分析", "第七章 命题与证明"};
        String[] bm8b = {"第一章 三角形的证明及其应用", "第二章 不等式与不等式组", "第三章 图形的平移与旋转",
                "第四章 因式分解", "第五章 分式与分式方程", "第六章 平行四边形"};
        put("数学", "八年级上册", BSD, bm8a);
        put("数学", "八年级下册", BSD, bm8b);

        // 八上
        sec("数学", "八年级上册", BSD, bm8a[0], "1.1", "探索勾股定理");
        sec("数学", "八年级上册", BSD, bm8a[0], "1.2", "一定是直角三角形吗");
        sec("数学", "八年级上册", BSD, bm8a[0], "1.3", "勾股定理的应用");
        sec("数学", "八年级上册", BSD, bm8a[1], "2.1", "认识实数");
        sec("数学", "八年级上册", BSD, bm8a[1], "2.2", "平方根与立方根");
        sec("数学", "八年级上册", BSD, bm8a[1], "2.3", "二次根式");
        sec("数学", "八年级上册", BSD, bm8a[2], "3.1", "确定位置");
        sec("数学", "八年级上册", BSD, bm8a[2], "3.2", "平面直角坐标系");
        sec("数学", "八年级上册", BSD, bm8a[2], "3.3", "轴对称与坐标变化");
        sec("数学", "八年级上册", BSD, bm8a[3], "4.1", "函数");
        sec("数学", "八年级上册", BSD, bm8a[3], "4.2", "认识一次函数");
        sec("数学", "八年级上册", BSD, bm8a[3], "4.3", "一次函数的图象");
        sec("数学", "八年级上册", BSD, bm8a[3], "4.4", "一次函数的应用");
        sec("数学", "八年级上册", BSD, bm8a[4], "5.1", "认识二元一次方程组");
        sec("数学", "八年级上册", BSD, bm8a[4], "5.2", "二元一次方程组的解法");
        sec("数学", "八年级上册", BSD, bm8a[4], "5.3", "二元一次方程组的应用");
        sec("数学", "八年级上册", BSD, bm8a[4], "5.4", "二元一次方程与一次函数");
        sec("数学", "八年级上册", BSD, bm8a[4], "5.5", "三元一次方程组");
        sec("数学", "八年级上册", BSD, bm8a[5], "6.1", "平均数与方差");
        sec("数学", "八年级上册", BSD, bm8a[5], "6.2", "中位数与箱线图");
        sec("数学", "八年级上册", BSD, bm8a[5], "6.3", "哪个团队收益大");
        sec("数学", "八年级上册", BSD, bm8a[6], "7.1", "为什么要证明");
        sec("数学", "八年级上册", BSD, bm8a[6], "7.2", "认识证明");
        sec("数学", "八年级上册", BSD, bm8a[6], "7.3", "平行线的证明");

        // 八下
        sec("数学", "八年级下册", BSD, bm8b[0], "1.1", "三角形内角和定理");
        sec("数学", "八年级下册", BSD, bm8b[0], "1.2", "等腰三角形");
        sec("数学", "八年级下册", BSD, bm8b[0], "1.3", "直角三角形");
        sec("数学", "八年级下册", BSD, bm8b[0], "1.4", "线段的垂直平分线");
        sec("数学", "八年级下册", BSD, bm8b[0], "1.5", "角平分线");
        sec("数学", "八年级下册", BSD, bm8b[1], "2.1", "不等式及其基本性质");
        sec("数学", "八年级下册", BSD, bm8b[1], "2.2", "一元一次不等式");
        sec("数学", "八年级下册", BSD, bm8b[1], "2.3", "一元一次不等式与一次函数");
        sec("数学", "八年级下册", BSD, bm8b[1], "2.4", "一元一次不等式组");
        sec("数学", "八年级下册", BSD, bm8b[2], "3.1", "图形的平移");
        sec("数学", "八年级下册", BSD, bm8b[2], "3.2", "图形的旋转");
        sec("数学", "八年级下册", BSD, bm8b[2], "3.3", "简单的图案设计");
        sec("数学", "八年级下册", BSD, bm8b[3], "4.1", "因式分解");
        sec("数学", "八年级下册", BSD, bm8b[3], "4.2", "提公因式法");
        sec("数学", "八年级下册", BSD, bm8b[3], "4.3", "公式法");
        sec("数学", "八年级下册", BSD, bm8b[4], "5.1", "分式及其基本性质");
        sec("数学", "八年级下册", BSD, bm8b[4], "5.2", "分式的运算");
        sec("数学", "八年级下册", BSD, bm8b[4], "5.3", "分式方程");
        sec("数学", "八年级下册", BSD, bm8b[5], "6.1", "平行四边形的性质");
        sec("数学", "八年级下册", BSD, bm8b[5], "6.2", "平行四边形的判定");
        sec("数学", "八年级下册", BSD, bm8b[5], "6.3", "三角形的中位线");

        // 数学：每章 2 个考点（bs<章序>a/bs<章序>b），共 13 章
        String[] bmAll = new String[]{bm8a[0], bm8a[1], bm8a[2], bm8a[3], bm8a[4], bm8a[5], bm8a[6],
                bm8b[0], bm8b[1], bm8b[2], bm8b[3], bm8b[4], bm8b[5]};
        String[] bmNo = new String[]{"1.1", "2.1", "3.2", "4.2", "5.2", "6.1", "7.2",
                "1.2", "2.2", "3.1", "4.2", "5.2", "6.1"};
        for (int i = 0; i < bmAll.length; i++) {
            link("bs" + (i + 1) + "a", bmAll[i], bmNo[i]);
            link("bs" + (i + 1) + "b", bmAll[i], bmNo[i]);
        }

        // ============ 英语 · 沪教版（沪教牛津 2024/2025 新教材） ============
        String[] eh8a = {"Unit 1 Water", "Unit 2 Digital life", "Unit 3 Curious minds", "Unit 4 Then and now",
                "Unit 5 Teamwork", "Unit 6 Life in the future"};
        String[] eh8b = {"Unit 1 Helping those in need", "Unit 2 Body language", "Unit 3 Comics and animation",
                "Unit 4 Arts and heritage", "Unit 5 Saving animals in danger", "Unit 6 Learning by doing"};
        put("英语", "八年级上册", HJ, eh8a);
        put("英语", "八年级下册", HJ, eh8b);
        for (int i = 0; i < eh8a.length; i++) {
            sec("英语", "八年级上册", HJ, eh8a[i], "U" + (i + 1) + ".1", "Reading & Vocabulary");
            sec("英语", "八年级上册", HJ, eh8a[i], "U" + (i + 1) + ".2", "Grammar & Writing");
        }
        for (int i = 0; i < eh8b.length; i++) {
            sec("英语", "八年级下册", HJ, eh8b[i], "U" + (i + 1) + ".1", "Reading & Vocabulary");
            sec("英语", "八年级下册", HJ, eh8b[i], "U" + (i + 1) + ".2", "Grammar & Writing");
        }
        for (int i = 0; i < eh8a.length; i++) link("hu" + (i + 1), eh8a[i], "U" + (i + 1) + ".1");
        for (int i = 0; i < eh8b.length; i++) link("hu" + (7 + i), eh8b[i], "U" + (i + 1) + ".1");
    }

    private static void link(String kid, String chapter, String no) {
        CH.put(kid, chapter);
        SECNO.put(kid, no);
    }
}
