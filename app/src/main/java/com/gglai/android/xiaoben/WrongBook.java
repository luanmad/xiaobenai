package com.gglai.android.xiaoben;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/**
 * 错题本本地存储（真实数据）。
 * 记录来源：练习答题答错自动收录；错题重练答对则标记为「已掌握」。
 */
public class WrongBook {

    public static class E {
        public String id = "";
        public String kid = "";
        public String subject = "";
        public String knowledge = "";
        public String stem = "";
        public String analysis = "";
        public String extend = "";
        public String level = "中等";
        public String last = "";
        public String source = "练习";   // 练习 / 作业批改
        public String edition = "";   // 教材版本：""=人教版，"北师大版"/"沪教版"
        public String term = "";      // 所属学期（如「七年级上册」），错题本按年级过滤的依据
        public String[] options;      // null 表示只有文字记录，不能重做
        public String image = "";     // 题干配图（assets 路径），重练与导出时还原
        public int correct = 0;
        public int type = 0;          // 0 单选 / 1 多选 / 2 判断
        public int[] correctArr;      // 多选题的正确项
        public int count = 1;
        public boolean mastered = false;
    }

    /** 高频错题分组：按知识点（kid）聚合 */
    public static class Group {
        public String kid = "";
        public String subject = "";
        public String title = "";
        public int questions = 0;   // 该考点下错题道数
        public int times = 0;       // 累计答错次数
        public int mastered = 0;    // 已掌握道数
        public String last = "";
        public String source = "练习";   // 练习 / 作业批改
        public String edition = "";   // 教材版本：""=人教版，"北师大版"/"沪教版"
        public boolean chapter = false;  // 章节测试聚合（kid 形如 @cm11）
    }

    private static final String PREF = "wrong_book";
    private static List<E> items;

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd").format(new Date());
    }

    /** 精确到秒的时间戳，错题本排序与展示都用它 */
    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }

    private static String dayAgo(int n) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, -n);
        return new SimpleDateFormat("yyyy-MM-dd").format(cal.getTime());
    }

    public static synchronized void init(Context c) {
        if (items != null) return;
        items = new ArrayList<E>();
        try {
            String s = sp(c).getString("items", "");
            if (s != null && s.length() > 0) {
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) items.add(fromJson(a.getJSONObject(i)));
            }
        } catch (Throwable ignored) {
        }
        // 不再塞演示错题：真实用户的错题本必须从 0 开始，否则会混进「不是自己错的题」
        normalize(c);                  // 老数据补学科/章名，避免一堆错题掉进「综合」
        purgeDemo(c);                   // 一次性清掉历史版本塞进去的 4 道演示错题
        save(c);
    }

    /** 老数据修正：章节题从 ckey 反查学科与章名；学科为空时按考点或题干重新归类 */
    private static void normalize(Context c) {
        boolean changed = false;
        for (E e : items) {
            String kid = e.kid == null ? "" : e.kid;
            if (kid.startsWith("@")) {
                String ck = kid.substring(1);
                String sub = ChapterBank.subjectOf(ck);
                String ch = ChapterBank.chapterName(ck);
                if (sub.length() > 0 && !sub.equals(e.subject)) { e.subject = sub; changed = true; }
                if (ch.length() > 0 && (e.knowledge == null || e.knowledge.length() == 0
                        || "章节测试".equals(e.knowledge) || "综合".equals(e.knowledge))) {
                    e.knowledge = ch;
                    changed = true;
                }
                if (e.source == null || e.source.length() == 0) { e.source = "练习"; changed = true; }
                if (e.term == null || e.term.length() == 0) {
                    String tm = ChapterBank.termOf(ck);
                    if (tm.length() > 0) { e.term = tm; changed = true; }
                }
                continue;
            }
            if (e.edition == null || e.edition.length() == 0) {
                if (kid.startsWith("@")) {
                    e.edition = ChapterBank.editionOf(kid.substring(1));
                } else {
                    Knowledge kk = Knowledge.byId(kid);
                    if (kk != null && kk.edition != null) e.edition = kk.edition;
                }
                if (e.edition == null) e.edition = "";
                if (e.edition.length() > 0) changed = true;
            }
            if (e.term == null || e.term.length() == 0) {
                Knowledge tk = Knowledge.byId(kid);
                if (tk != null) { e.term = tk.term; changed = true; }
            }
            if (e.subject == null || e.subject.length() == 0) {
                Knowledge k = Knowledge.byId(kid);
                if (k != null) {
                    e.subject = k.subject;
                    if (e.knowledge == null || e.knowledge.length() == 0) e.knowledge = k.title;
                    changed = true;
                } else {
                    String linked = Link.knowledgeIdOf((e.stem == null ? "" : e.stem) + " " + (e.analysis == null ? "" : e.analysis), "");
                    Knowledge lk = linked.length() == 0 ? null : Knowledge.byId(linked);
                    if (lk != null) {
                        e.kid = lk.id;
                        e.subject = lk.subject;
                        e.knowledge = lk.title;
                        changed = true;
                    }
                }
            }
        }
        if (changed) save(c);
    }

    /** 老版本首次启动会塞 4 道演示错题（m2/p1/c1/e1），一次性清掉，避免混进真实错题 */
    private static void purgeDemo(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences("wrong_book", Context.MODE_PRIVATE);
        if (sp.getBoolean("demo_purged", false)) return;
        java.util.Set<String> ids = new java.util.HashSet<String>();
        String[] prefer = {"m2", "p1", "c1", "e1"};
        for (String k : prefer) {
            for (Data.Q q : Bank.ALL) {
                if (k.equals(q.kid)) {
                    ids.add(q.kid + "#" + Math.abs(q.stem.hashCode()));
                    break;
                }
            }
        }
        boolean changed = false;
        for (int i = items.size() - 1; i >= 0; i--) {
            if (ids.contains(items.get(i).id)) { items.remove(i); changed = true; }
        }
        sp.edit().putBoolean("demo_purged", true).apply();
        if (changed) save(c);
    }

    /** 首次种子：从题库里挑 4 道不同考点的题，标记为「练习中做错过」 */
    private static void seed() {
        String[] prefer = {"m2", "p1", "c1", "e1", "b1", "h1", "g1", "d1"};
        int[] counts = {3, 2, 2, 1};
        int added = 0;
        for (int i = 0; i < prefer.length && added < 4; i++) {
            List<Data.Q> pool = new ArrayList<Data.Q>();
            for (Data.Q q : Bank.ALL) if (prefer[i].equals(q.kid)) pool.add(q);
            if (pool.isEmpty()) continue;
            Data.Q q = pool.get(0);
            E e = fromQ(q);
            e.count = counts[Math.min(added, counts.length - 1)];
            e.last = dayAgo(added * 2 + 1);
            items.add(e);
            added++;
        }
    }

    private static E fromQ(Data.Q q) {
        E e = new E();
        e.kid = q.kid;
        e.stem = q.stem;
        e.options = q.options;
        e.image = q.image == null ? "" : q.image;
        e.correct = q.correct;
        e.type = q.type;
        e.correctArr = q.correctArr;
        e.analysis = q.analysis;
        e.extend = q.extend;
        e.level = q.level;
        e.id = q.kid + "#" + Math.abs(q.stem.hashCode());
        Knowledge k = Knowledge.byId(q.kid);
        if (q.kid != null && q.kid.startsWith("@")) {
            String ck = q.kid.substring(1);
            e.subject = ChapterBank.subjectOf(ck);
            e.knowledge = ChapterBank.chapterName(ck);   // 章名，能区分是哪一章
            e.edition = ChapterBank.editionOf(ck);
        } else {
            e.subject = k == null ? (q.subject == null ? "" : q.subject) : k.subject;
            e.knowledge = k == null ? "" : k.title;
            e.edition = k == null ? "" : (k.edition == null ? "" : k.edition);
        }
        e.term = e.kid != null && e.kid.startsWith("@")
                ? ChapterBank.termOf(e.kid.substring(1)) : (k == null ? "" : k.term);
        e.last = now();
        return e;
    }

    /**
     * 作业批改收录：这批题来自「拍照检查」，没有选项、不能重做，但有学生答案 / 正确答案 / 错因。
     * 单独一个入口，是为了把 id、学科、来源都写清楚，避免和题库题混在一起后「找不到」。
     * @return 收录后的 id
     */
    public static synchronized String addCheck(Context c, String no, String subject, String stem,
                                               String student, String answer, String reason) {
        init(c);
        String text = (stem == null || stem.trim().length() == 0) ? ("作业第 " + no + " 题") : stem.trim();
        String id = "check#" + Math.abs((no + "|" + text).hashCode());
        E found = null;
        for (E e : items) if (e.id.equals(id) || (e.source.equals("作业批改") && e.stem.equals(text))) { found = e; break; }
        if (found == null) {
            found = new E();
            found.id = id;
            // 能高置信匹配到考点就归到考点下，匹配不到才留在「作业批改」分组，避免乱归类
            String linked = Link.knowledgeIdOf(text + " " + (reason == null ? "" : reason) + " " + (answer == null ? "" : answer), subject);
            Knowledge lk = linked.length() == 0 ? null : Knowledge.byId(linked);
            found.kid = lk == null ? "check" : lk.id;
            found.source = "作业批改";
            found.subject = (subject == null || subject.trim().length() == 0)
                    ? (lk == null ? "" : lk.subject) : subject.trim();
            found.knowledge = lk == null ? ("作业批改 · 第 " + no + " 题") : lk.title;
            found.stem = text;
            found.count = 1;
            items.add(0, found);
        } else {
            found.count++;
        }
        found.mastered = false;
        found.last = now();
        found.options = null;
        found.correct = -1;
        found.level = "作业";
        StringBuilder sb = new StringBuilder();
        sb.append("学生写的：").append(student == null || student.length() == 0 ? "（空）" : student);
        sb.append("\n正确答案：").append(answer == null || answer.length() == 0 ? "—" : answer);
        if (reason != null && reason.length() > 0) sb.append("\n错因：").append(reason);
        found.analysis = sb.toString();
        save(c);
        return found.id;
    }

    /** 练习答错自动收录；已存在则错误次数 +1 并重新进入待重练 */
    public static synchronized void add(Context c, Data.Q q) {
        init(c);
        E found = null;
        for (E e : items) {
            if (e.stem.equals(q.stem)) {
                found = e;
                break;
            }
        }
        if (found == null) {
            found = fromQ(q);
            found.count = 1;
            items.add(0, found);
        } else {
            found.count++;
            found.mastered = false;
            found.last = now();
        }
        save(c);
    }

    /** 错题重练结果：答对即记为已掌握（仍保留在错题本，统计里算掌握率） */
    public static synchronized void mark(Context c, String stem, boolean right) {
        init(c);
        for (E e : items) {
            if (!e.stem.equals(stem)) continue;
            e.last = now();
            if (right) e.mastered = true;
            break;
        }
        save(c);
    }

    public static synchronized List<E> all(Context c) {
        init(c);
        String g = Grade.current(c);
        List<E> r = new ArrayList<E>();
        for (E e : items) {
            String t = termOf(e);
            // 学期未知（如未关联知识点的拍照批改）不隐藏；已知学期则只显示当前年级
            if (t.length() == 0 || Grade.gradeOfTerm(t).equals(g)) r.add(e);
        }
        return r;
    }

    /** 错题所属学期：优先用记录里的 term，其次按 kid 反查 */
    public static String termOf(E e) {
        if (e == null) return "";
        if (e.term != null && e.term.length() > 0) return e.term;
        String kid = e.kid == null ? "" : e.kid;
        if (kid.startsWith("@")) return ChapterBank.termOf(kid.substring(1));
        Knowledge k = Knowledge.byId(kid);
        return k == null ? "" : k.term;
    }

    public static synchronized E byId(Context c, String id) {
        init(c);
        for (E e : items) if (e.id.equals(id)) return e;
        return null;   // 找不到就是 null，别拿第一道题冒充，否则会「点开却是别的题」
    }

    public static boolean isChapter(E e) {
        return e != null && e.kid != null && e.kid.startsWith("@");
    }

    /** 清空所有「已掌握」的错题记录，返回删除条数 */
    public static synchronized int clearMastered(Context c) {
        init(c);
        int n = 0;
        for (int i = items.size() - 1; i >= 0; i--) {
            if (!items.get(i).mastered) continue;
            items.remove(i);
            n++;
        }
        if (n > 0) save(c);
        return n;
    }

    private static final String KEY_SORT = "sort_desc";

    /** 错题列表排序偏好：true = 时间倒序（最新在前），默认 true */
    public static boolean sortDesc(Context c) {
        return sp(c).getBoolean(KEY_SORT, true);
    }

    public static void setSortDesc(Context c, boolean desc) {
        sp(c).edit().putBoolean(KEY_SORT, desc).apply();
    }

    /** 按时间排序后的列表（默认最新在前，可切正序） */
    public static synchronized List<E> sorted(Context c, boolean desc) {
        List<E> r = all(c);
        Collections.sort(r, new Comparator<E>() {
            @Override
            public int compare(E a, E b) {
                String x = a.last == null ? "" : a.last, y = b.last == null ? "" : b.last;
                return y.compareTo(x);
            }
        });
        if (!desc) Collections.reverse(r);
        return r;
    }

    /** 清空全部错题（测试/重置用） */
    public static synchronized void clearAll(Context c) {
        init(c);
        items.clear();
        save(c);
    }

    public static synchronized void delete(Context c, String id) {
        init(c);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(id)) {
                items.remove(i);
                break;
            }
        }
        save(c);
    }

    /** 待重练池：有选项（可以真的重做）且未掌握 */
    public static synchronized List<E> pool(Context c, String kid) {
        return pool(c, kid, null);
    }

    /** 待重练池（可按学科过滤）：subject 为空或「全部」表示不限制 */
    public static synchronized List<E> pool(Context c, String kid, String subject) {
        init(c);
        List<E> r = new ArrayList<E>();
        // 组卷顺序 = 错题列表默认顺序（最近错的先出），否则刚做错的题永远排不进前十
        for (E e : sorted(c, true)) {
            if (e.options == null || e.options.length == 0) continue;
            if (e.mastered) continue;
            if (kid != null && kid.length() > 0 && !kid.equals(e.kid)) continue;
            if (!matchSubject(e, subject)) continue;
            r.add(e);
        }
        return r;
    }

    /** 学科匹配：记录里没写学科时用 kid 反查考点学科，避免老数据落到「全部」里看不见 */
    /** 展示用学科：真实学科 > 章节 key 反查 > 考点 > 综合（不再把章节题显示成「综合」） */
    public static String subjectOf(E e) {
        String s = e.subject == null ? "" : e.subject.trim();
        if (s.length() > 0) return s;
        if (isChapter(e)) {
            String x = ChapterBank.subjectOf(e.kid.substring(1));
            if (x.length() > 0) return x;
        }
        Knowledge k = Knowledge.byId(e.kid);
        return k == null ? "综合" : k.subject;
    }

    /** 展示用标题：章节题显示章名，知识点题显示考点名，其余退回记录里的标题 */
    /** 教材版本展示名："" 显示为人教版 */
    public static String editionOf(E e) {
        String x = e == null || e.edition == null ? "" : e.edition.trim();
        return x.length() == 0 ? "人教版" : x;
    }

    public static String titleOf(E e) {
        if (isChapter(e)) {
            String x = ChapterBank.chapterName(e.kid.substring(1));
            if (x.length() > 0) return x;
        }
        Knowledge k = Knowledge.byId(e.kid);
        if (k != null) return k.title;
        String t = e.knowledge == null ? "" : e.knowledge.trim();
        if (t.length() > 0 && !"综合".equals(t) && !"章节测试".equals(t)) return t;
        return "未归类考点";
    }

    private static boolean matchSubject(E e, String subject) {
        if (subject == null || subject.trim().length() == 0 || "全部".equals(subject)) return true;
        String s = e.subject == null ? "" : e.subject.trim();
        if (s.length() == 0) {
            Knowledge k = Knowledge.byId(e.kid);
            s = k == null ? "" : k.subject;
        }
        if ("综合".equals(subject)) return s.length() == 0 || "综合".equals(s);
        return subject.equals(s);
    }

    public static synchronized List<Data.Q> poolQuestions(Context c, String kid, int limit) {
        return poolQuestions(c, null, kid, limit);
    }

    /** 按学科 + 考点组卷（subject 为空表示全部学科） */
    public static synchronized List<Data.Q> poolQuestions(Context c, String subject, String kid, int limit) {
        List<Data.Q> r = new ArrayList<Data.Q>();
        for (E e : pool(c, kid, subject)) {
            if (r.size() >= limit) break;
            Data.Q q = new Data.Q(e.stem, e.options, e.correct, e.analysis, e.kid, e.level, e.extend);
            q.subject = e.subject == null ? "" : e.subject;
            q.type = e.type;
            q.correctArr = e.correctArr;
            r.add(q);
        }
        return r;
    }

    public static synchronized List<Group> groups(Context c) {
        return groups(c, null);
    }

    /** 高频错题分组（可按学科过滤） */
    public static synchronized List<Group> groups(Context c, String subject) {
        init(c);
        List<Group> gs = new ArrayList<Group>();
        for (E e : items) {
            if (!matchSubject(e, subject)) continue;
            Group g = null;
            for (Group x : gs) if (x.kid.equals(e.kid)) { g = x; break; }
            if (g == null) {
                g = new Group();
                g.kid = e.kid;
                g.subject = e.subject;
                g.title = e.knowledge;
                g.chapter = e.kid != null && e.kid.startsWith("@");
                gs.add(g);
            }
            g.questions++;
            g.times += Math.max(1, e.count);
            if (e.mastered) g.mastered++;
            if (e.last != null && (g.last == null || g.last.compareTo(e.last) < 0)) g.last = e.last;
        }
        Collections.sort(gs, new Comparator<Group>() {
            @Override
            public int compare(Group a, Group b) {
                if (a.times != b.times) return b.times - a.times;
                return b.questions - a.questions;
            }
        });
        return gs;
    }

    public static synchronized int total(Context c) {
        return all(c).size();
    }

    public static synchronized int total(Context c, String subject) {
        if (subject == null || subject.length() == 0 || "全部".equals(subject)) return all(c).size();
        int n = 0;
        for (E e : all(c)) if (matchSubject(e, subject)) n++;
        return n;
    }

    public static synchronized int pending(Context c) {
        return pool(c, null).size();
    }

    public static synchronized int pending(Context c, String subject) {
        return pool(c, null, subject).size();
    }

    public static int masteredRate(Context c, String subject) {
        List<E> a = new ArrayList<E>();
        for (E e : all(c)) if (matchSubject(e, subject)) a.add(e);
        if (a.isEmpty()) return 0;
        int m = 0;
        for (E e : a) if (e.mastered) m++;
        return (int) Math.round(m * 100.0 / a.size());
    }

    public static int weeklyNew(Context c) {
        String from = dayAgo(6);
        int n = 0;
        for (E e : all(c)) if (e.last != null && e.last.compareTo(from) >= 0) n++;
        return n;
    }

    public static int masteredRate(Context c) {
        List<E> a = all(c);
        if (a.isEmpty()) return 0;
        int m = 0;
        for (E e : a) if (e.mastered) m++;
        return (int) Math.round(m * 100.0 / a.size());
    }

    private static void save(Context c) {
        try {
            JSONArray a = new JSONArray();
            for (E e : items) a.put(toJson(e));
            sp(c).edit().putString("items", a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject toJson(E e) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", e.id);
        o.put("kid", e.kid);
        o.put("subject", e.subject);
        o.put("knowledge", e.knowledge);
        o.put("edition", e.edition == null ? "" : e.edition);
        o.put("term", e.term == null ? "" : e.term);
        o.put("stem", e.stem);
        o.put("analysis", e.analysis);
        o.put("extend", e.extend);
        o.put("level", e.level);
        o.put("last", e.last);
        o.put("source", e.source);
        o.put("correct", e.correct);
        o.put("type", e.type);
        if (e.correctArr != null) {
            JSONArray ca = new JSONArray();
            for (int i : e.correctArr) ca.put(i);
            o.put("corrects", ca);
        }
        o.put("count", e.count);
        o.put("mastered", e.mastered);
        if (e.options != null) {
            JSONArray op = new JSONArray();
            for (String s : e.options) op.put(s);
            o.put("options", op);
            if (e.image != null && e.image.length() > 0) o.put("image", e.image);
        }
        return o;
    }

    private static E fromJson(JSONObject o) throws Exception {
        E e = new E();
        e.id = o.optString("id");
        e.kid = o.optString("kid");
        e.subject = o.optString("subject");
        e.knowledge = o.optString("knowledge");
        e.edition = o.optString("edition", "");
        e.term = o.optString("term", "");
        e.stem = o.optString("stem");
        e.analysis = o.optString("analysis");
        e.extend = o.optString("extend");
        e.level = o.optString("level", "中等");
        e.last = o.optString("last");
        e.source = o.optString("source", "练习");
        e.correct = o.optInt("correct");
        e.type = o.optInt("type", 0);
        JSONArray ca = o.optJSONArray("corrects");
        if (ca != null) {
            e.correctArr = new int[ca.length()];
            for (int i = 0; i < ca.length(); i++) e.correctArr[i] = ca.optInt(i);
            if (e.correctArr.length > 1) e.type = 1;
        }
        e.count = Math.max(1, o.optInt("count", 1));
        e.mastered = o.optBoolean("mastered", false);
        JSONArray op = o.optJSONArray("options");
        if (op != null && op.length() > 0) {
            e.options = new String[op.length()];
            for (int i = 0; i < op.length(); i++) e.options[i] = op.optString(i);
        }
        e.image = o.optString("image", "");
        return e;
    }
}
