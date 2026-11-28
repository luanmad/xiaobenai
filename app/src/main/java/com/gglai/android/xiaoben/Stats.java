package com.gglai.android.xiaoben;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 真实学习统计：本地记录答题数、正确数、打卡日期，全部来自用户实际操作。 */
public class Stats {

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("learn_stats", Context.MODE_PRIVATE);
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd").format(new Date());
    }

    public static void record(Context c, boolean right) {
        SharedPreferences p = sp(c);
        int a = p.getInt("answered", 0) + 1;
        int ok = p.getInt("correct", 0) + (right ? 1 : 0);
        p.edit().putInt("answered", a).putInt("correct", ok).apply();
        markDay(c);
    }

    public static void markDay(Context c) {
        SharedPreferences p = sp(c);
        String list = p.getString("days", "");
        String d = today();
        if (("," + list + ",").contains("," + d + ",")) return;
        String nl = list.isEmpty() ? d : list + "," + d;
        p.edit().putString("days", nl).apply();
    }

    /** 今日答题数（所有练习合计） */
    public static int answeredToday(Context c) {
        return daily(c, today())[0];
    }

    /** 今日口算已答题数（口算练习单独的计数器） */
    public static int oralToday(Context c) {
        return sp(c).getInt("oral_" + today(), 0);
    }

    /** 口算作答：全局统计 + 今日口算计数 */
    public static void recordOral(Context c, boolean right) {
        record(c, right);
        SharedPreferences p = sp(c);
        String k = "oral_" + today();
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply();
    }

    public static boolean todayDone(Context c) {
        return ("," + sp(c).getString("days", "") + ",").contains("," + today() + ",");
    }

    public static int answered(Context c) {
        return sp(c).getInt("answered", 0);
    }

    public static int correct(Context c) {
        return sp(c).getInt("correct", 0);
    }

    public static int wrong(Context c) {
        return Math.max(0, answered(c) - correct(c)) + Data.WRONG.size();
    }

    public static int rate(Context c) {
        int a = answered(c);
        return a == 0 ? 0 : (int) Math.round(correct(c) * 100.0 / a);
    }

    /** 连续打卡天数：从今天往前数连续有记录的日期 */
    public static int streak(Context c) {
        String list = sp(c).getString("days", "");
        if (list.isEmpty()) return 0;
        List<String> ds = new ArrayList<String>();
        Collections.addAll(ds, list.split(","));
        Calendar cal = Calendar.getInstance();
        int n = 0;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        while (true) {
            String d = f.format(cal.getTime());
            if (ds.contains(d)) {
                n++;
                cal.add(Calendar.DAY_OF_MONTH, -1);
            } else {
                break;
            }
            if (n > 400) break;
        }
        return n;
    }

    public static int totalDays(Context c) {
        String list = sp(c).getString("days", "");
        if (list.isEmpty()) return 0;
        return list.split(",").length;
    }

    /** 答题时按天、按考点各记一笔，供学习报告使用 */
    public static void recordAnswer(Context c, String kid, boolean right) {
        record(c, right);
        String d = today();
        SharedPreferences p = sp(c);
        try {
            JSONObject daily = new JSONObject(p.getString("daily", "{}"));
            int[] dv = arr(daily.optJSONArray(d));
            daily.put(d, new org.json.JSONArray(new int[]{dv[0] + 1, dv[1] + (right ? 1 : 0)}));
            p.edit().putString("daily", daily.toString()).apply();

            if (kid != null && kid.length() > 0) {
                JSONObject kids = new JSONObject(p.getString("kids", "{}"));
                int[] kv = arr(kids.optJSONArray(kid));
                org.json.JSONArray kj = new org.json.JSONArray();
                kj.put(kv[0] + 1);
                kj.put(kv[1] + (right ? 1 : 0));
                kids.put(kid, kj);
                p.edit().putString("kids", kids.toString()).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static int[] arr(org.json.JSONArray a) {
        if (a == null) return new int[]{0, 0};
        return new int[]{a.optInt(0, 0), a.optInt(1, 0)};
    }

    /** 某一天 [答对, 答题]；下标 0 是答题数、1 是正确数 */
    public static int[] daily(Context c, String date) {
        try {
            JSONObject daily = new JSONObject(sp(c).getString("daily", "{}"));
            return arr(daily.optJSONArray(date));
        } catch (Throwable t) {
            return new int[]{0, 0};
        }
    }

    /** 近 n 天（含今天）的日期列表，从早到晚 */
    public static List<String> recentDays(int n) {
        List<String> r = new ArrayList<String>();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, -(n - 1));
        for (int i = 0; i < n; i++) {
            r.add(f.format(cal.getTime()));
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        return r;
    }

    /** kid → [答题数, 正确数] */
    public static Map<String, int[]> perKid(Context c) {
        Map<String, int[]> m = new HashMap<String, int[]>();
        try {
            JSONObject kids = new JSONObject(sp(c).getString("kids", "{}"));
            java.util.Iterator<String> it = kids.keys();
            while (it.hasNext()) {
                String k = it.next();
                m.put(k, arr(kids.optJSONArray(k)));
            }
        } catch (Throwable ignored) {
        }
        return m;
    }

    /** 学科 → [答题数, 正确数]，考点按 Knowledge 归类；找不到考点的记录不计入 */
    public static Map<String, int[]> perSubject(Context c) {
        Map<String, int[]> m = new HashMap<String, int[]>();
        for (Map.Entry<String, int[]> e : perKid(c).entrySet()) {
            Knowledge k = Knowledge.byId(e.getKey());
            if (k == null) continue;
            int[] v = m.get(k.subject);
            if (v == null) {
                v = new int[]{0, 0};
                m.put(k.subject, v);
            }
            v[0] += e.getValue()[0];
            v[1] += e.getValue()[1];
        }
        return m;
    }

    /** 已练过的考点数（含只练 1 题的） */
    public static int learnedPoints(Context c) {
        int n = 0;
        for (Map.Entry<String, int[]> e : perKid(c).entrySet()) {
            if (e.getValue()[0] > 0 && Knowledge.byId(e.getKey()) != null) n++;
        }
        return n;
    }

    /** 近 n 天答题总数/正确数 */
    public static int[] window(Context c, int n) {
        int a = 0, ok = 0;
        for (String d : recentDays(n)) {
            int[] v = daily(c, d);
            a += v[0];
            ok += v[1];
        }
        return new int[]{a, ok};
    }

    /** 近 n 天打卡天数 */
    public static int daysInWindow(Context c, int n) {
        int n2 = 0;
        List<String> days = recentDays(n);
        String list = sp(c).getString("days", "");
        for (String d : days) if (("," + list + ",").contains("," + d + ",")) n2++;
        return n2;
    }
}
