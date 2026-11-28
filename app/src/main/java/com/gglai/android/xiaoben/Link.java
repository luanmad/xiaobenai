package com.gglai.android.xiaoben;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 错题 ↔ 知识点关联：只在「够确定」时才建立链接。
 * 规则：从考点标题、tags、考点清单里抽词，看这些词在题干 + 解析里命中了几个，
 * 至少命中 2 个不同词、且明显多于第二名，才认为相关；否则返回空串，
 * 界面上就显示「暂未匹配到考点」，绝不硬塞一个不相干的考点。
 */
public class Link {

    /** 返回最可能的考点 id，匹配不到返回 "" */
    public static String knowledgeIdOf(String text, String subjectHint) {
        if (text == null || text.trim().length() < 6) return "";
        String body = text.replace("\n", " ");
        String best = "";
        int bestScore = 0, second = 0;

        for (Knowledge k : Knowledge.ALL) {
            if (subjectHint != null && subjectHint.length() > 0 && !subjectHint.equals(k.subject)) continue;
            int score = score(k, body);
            if (score > bestScore) {
                second = bestScore;
                bestScore = score;
                best = k.id;
            } else if (score > second) {
                second = score;
            }
        }
        if (bestScore >= 2 && bestScore > second) return best;
        return "";
    }

    public static String knowledgeIdOf(WrongBook.E e) {
        if (e == null) return "";
        if (e.kid != null && e.kid.length() > 0 && Knowledge.byId(e.kid) != null) return e.kid;
        return knowledgeIdOf(e.stem + " " + (e.analysis == null ? "" : e.analysis), e.subject);
    }

    /** 命中词数（不同词才算一次） */
    private static int score(Knowledge k, String body) {
        Set<String> tokens = tokens(k);
        int hit = 0;
        for (String t : tokens) {
            if (t.length() < 2) continue;
            if (body.contains(t)) hit++;
        }
        return hit;
    }

    private static Set<String> tokens(Knowledge k) {
        Set<String> ts = new LinkedHashSet<String>();
        add(ts, k.title);
        add(ts, k.tags);
        add(ts, k.intro);
        if (k.points != null) {
            for (String line : k.points.split("\n")) add(ts, line);
        }
        ts.remove("");
        return ts;
    }

    /** 把一句话拆成可用于比对的片段：整句 + 按标点/的/与 切开后的短语 */
    private static void add(Set<String> out, String raw) {
        if (raw == null) return;
        String s = raw.trim();
        if (s.length() >= 2) out.add(s);
        for (String seg : s.split("[，。、；：/（）()\\s「」『』“”\"'—·]+")) {
            String t = seg.trim();
            if (t.length() >= 2 && t.length() <= 12) out.add(t);
        }
        for (String seg : s.split("的|与|和|及其|及")) {
            String t = seg.trim();
            if (t.length() >= 3 && t.length() <= 12) out.add(t);
        }
    }

    /** 该考点下适合「举一反三」的变式题：同考点题库题，排除错题本身 */
    public static List<Data.Q> variantQuestions(String kid, String excludeStem, int limit) {
        List<Data.Q> r = new ArrayList<Data.Q>();
        for (Data.Q q : Bank.forKidFill(kid, limit + 1)) {
            if (excludeStem != null && excludeStem.equals(q.stem)) continue;
            r.add(q);
            if (r.size() >= limit) break;
        }
        return r;
    }
}
