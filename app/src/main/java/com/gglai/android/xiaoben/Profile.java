package com.gglai.android.xiaoben;

import android.content.Context;
import android.content.SharedPreferences;

/** 个人资料：用户自己填写，保存在本机。 */
public class Profile {

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("profile", Context.MODE_PRIVATE);
    }

    public static String get(Context c, String key, String def) {
        return sp(c).getString(key, def);
    }

    public static void set(Context c, String key, String value) {
        sp(c).edit().putString(key, value).apply();
    }

    public static String name(Context c) {
        return get(c, "name", "小笨同学");
    }

    public static String phone(Context c) {
        return get(c, "phone", "");
    }

    /** 当前身份：学生 / 老师 / 家长（本地保存，影响首页与作业中心的展示） */
    public static String role(Context c) {
        return get(c, "role", "学生");
    }

    public static void setRole(Context c, String role) {
        set(c, "role", role);
    }

    /** 教材版本（数学/英语可切）：返回「人教版」「北师大版」「沪教版」等 */
    public static String edition(Context c, String subject) {
        String def = Edition.hasEdition(subject) ? Edition.RJ : Edition.RJ;
        return get(c, "edition_" + subject, def);
    }

    /** 给 Textbook/Knowledge 用的 edition 值：人教版返回空串（默认版本） */
    public static String editionCode(Context c, String subject) {
        String e = edition(c, subject);
        return Edition.RJ.equals(e) ? "" : e;
    }

    public static void setEdition(Context c, String subject, String edition) {
        set(c, "edition_" + subject, edition);
    }

    public static String grade(Context c) {
        return Grade.normalize(get(c, "grade", "八年级"));
    }

    public static String subject(Context c) {
        return get(c, "subject", "数学 / 物理 / 英语");
    }

    public static String school(Context c) {
        return get(c, "school", "");
    }

    public static String className(Context c) {
        return get(c, "class", "八年级 3 班");
    }

    public static String textbook(Context c) {
        return get(c, "textbook", "人教版");
    }

    public static String remind(Context c) {
        return get(c, "remind", "19:30");
    }

    public static String parentPhone(Context c) {
        return get(c, "parent_phone", "");
    }

    /** 手机号打码：138****0000 */
    public static String maskedPhone(Context c) {
        String p = phone(c);
        if (p.isEmpty()) return "未填写";
        if (p.length() < 7) return p;
        return p.substring(0, 3) + "****" + p.substring(p.length() - 4);
    }
}
