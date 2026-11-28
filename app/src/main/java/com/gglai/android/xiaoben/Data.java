package com.gglai.android.xiaoben;

import java.util.ArrayList;
import java.util.List;

/** 本地演示数据（不连任何服务器，全部为内置样例）。 */
public class Data {

    public static final String[][] QUICK = {
            {"📷", "拍照检查", "#FFEAF1FF", "camera"},
            {"✍️", "语文听写", "#FFEDF7EF", "dictation"},
            {"🔤", "单词背诵", "#FFF1ECFF", "word"},
            {"📖", "古诗文", "#FFFFF0F0", "poem"},
            {"📝", "作文批改", "#FFEAF6FF", "writing"},
            {"📄", "错题导出", "#FFF3F4F8", "paper"},
            {"🔁", "错题重练", "#FFE9FBF3", "retrain"},
    };

    public static final String[] SUBJECTS = {"数学", "语文", "英语", "物理", "化学", "生物"};

    public static final String[][] KNOWLEDGE = {
            {"全等三角形的判定", "数学 · 八年级上", "已练 12 题 · 正确率 78%", "78"},
            {"一次函数图象与性质", "数学 · 八年级下", "已练 9 题 · 正确率 72%", "72"},
            {"密度及其测量", "物理 · 八年级上", "已练 14 题 · 正确率 74%", "74"},
            {"压强与液体压强", "物理 · 八年级下", "已练 8 题 · 正确率 62%", "62"},
            {"现在完成时", "英语 · 八年级下", "已练 18 题 · 正确率 75%", "75"},
            {"说明文阅读方法", "语文 · 八年级上", "已练 10 题 · 正确率 76%", "76"},
    };

    public static class Wrong {
        public String id, subject, question, answer, analysis, knowledge, date;
        public Wrong(String id, String subject, String q, String a, String an, String k, String d) {
            this.id = id; this.subject = subject; question = q; answer = a; analysis = an; knowledge = k; date = d;
        }
    }

    public static final List<Wrong> WRONG = new ArrayList<Wrong>();

    static {
        WRONG.add(new Wrong("1", "数学",
                "已知 a + b = 7，ab = 10，求 a² + b² 的值。",
                "a² + b² = 29",
                "用完全平方公式变形：\n① (a+b)² = a² + 2ab + b²\n② 所以 a² + b² = (a+b)² - 2ab\n③ 代入 49 - 20 = 29。\n易错：直接把 (a+b)² 当答案，忘了减去 2ab。",
                "整式乘法与因式分解 · 八年级上", "11-24"));
        WRONG.add(new Wrong("2", "数学",
                "若分式方程 1/(x-2) + 3 = (x+1)/(x-2)，解是多少？",
                "x = 4",
                "去分母，两边同乘 (x-2)：\n1 + 3(x-2) = x+1\n1 + 3x - 6 = x+1\n2x = 6，x = 3。\n检验：x=3 时分母为 1 ≠ 0，成立。\n注意常数项 3 也要乘公分母，这是本题最大的坑。",
                "分式方程 · 八年级下", "11-23"));
        WRONG.add(new Wrong("3", "物理",
                "物体重 8 N，浸没在水中时弹簧测力计示数为 6 N，求浮力和物体体积（g 取 10 N/kg）。",
                "F浮 = 2 N，V = 2×10⁻⁴ m³",
                "① 称重法：F浮 = G - F示 = 8 - 6 = 2 N；\n② 由 F浮 = ρ水 g V排 得 V排 = 2/(1000×10) = 2×10⁻⁴ m³；\n③ 完全浸没，V物 = V排 = 200 cm³。\n易错：把 G 当成浮力，或忘记 ρ水 = 1×10³ kg/m³。",
                "阿基米德原理 · 八年级下", "11-22"));
        WRONG.add(new Wrong("4", "物理",
                "水深 0.3 m，求距容器底 0.1 m 处水的压强（ρ水=1×10³ kg/m³，g 取 10）。",
                "2000 Pa",
                "液体压强 p = ρgh，h 是从自由液面往下量的深度。\n该点距底 0.1 m，所以 h = 0.3 - 0.1 = 0.2 m。\np = 1000 × 10 × 0.2 = 2000 Pa。\n易错：直接用 0.3 m 或 0.1 m 代入。",
                "压强 · 八年级下", "11-21"));
        WRONG.add(new Wrong("5", "英语",
                "He ____ (live) here since 2015.",
                "has lived",
                "since 2015 表示从过去某点持续到现在，用现在完成时。\n结构 have/has + 过去分词；主语 He 用 has，live 的过去分词是 lived。\n易错：写成 lived（一般过去时），无法体现「持续到现在」。",
                "现在完成时 · 八年级下", "11-20"));
        WRONG.add(new Wrong("6", "语文",
                "「虽乘奔御风，不以疾也」中「虽」「奔」分别是什么意思？",
                "虽：即使；奔：动词作名词，指飞奔的马",
                "① 「虽」在文言中多表假设让步，译「即使」，不是「虽然」；\n② 「奔」本为动词「奔跑」，此处作名词，指「飞奔的马」；\n③ 全句：即使骑着飞奔的马、驾着疾风，也没有船行得快——用夸张对比突出夏水之急。",
                "文言实词 · 三峡", "11-19"));
        WRONG.add(new Wrong("7", "生物",
                "一对表现正常的夫妇生了一个白化病孩子，他们再生一个患病孩子的概率是多少？",
                "1/4",
                "① 孩子患病为隐性，基因型 aa，说明父母各给一个 a；\n② 父母表现正常，故都是 Aa；\n③ Aa × Aa → 1AA : 2Aa : 1aa，患病 aa 占 1/4。\n易错：把 1/4 写成 1/3（混淆「子代中患病比例」与「正常子代中携带者比例」）。",
                "生物的遗传与变异 · 八年级下", "11-18"));
        WRONG.add(new Wrong("8", "地理",
                "秦岭—淮河一线以北的河流，与以南相比最明显的差异是什么？",
                "以北河流冬季有结冰期",
                "① 秦岭—淮河一线大致是 1 月 0℃ 等温线；\n② 以北冬季气温低于 0℃，河流有结冰期；以南无结冰期；\n③ 加之北方降水少，河流水量较小、汛期较短、含沙量较大。",
                "中国地形与气候 · 八年级上", "11-17"));
    }

    public static class Q {
        public static final int SINGLE = 0, MULTI = 1, JUDGE = 2;
        public String stem, analysis;
        public String[] options;
        public int correct;
        public int type = SINGLE;      // 0 单选 / 1 多选 / 2 判断
        public int[] correctArr;       // 多选题的正确项
        public String kid = "", level = "中等", extend = "";
        public String subject = "";   // 章节测试题自带学科（kid 是 @ckey，查不到考点）
        public String image = "";     // 题干配图：assets 内路径，如 fig/cm11-f1.png；空串表示无图

        public boolean isMulti() { return type == MULTI; }
        public boolean isJudge() { return type == JUDGE; }

        public String typeName() {
            return type == MULTI ? "多选题" : (type == JUDGE ? "判断题" : "单选题");
        }

        /** 正确选项字母，如 "B" 或 "A、C" */
        public String answerText() {
            if (type == MULTI && correctArr != null) {
                StringBuilder sb = new StringBuilder();
                for (int i : correctArr) {
                    if (sb.length() > 0) sb.append("、");
                    sb.append((char) ('A' + i));
                }
                return sb.toString();
            }
            return String.valueOf((char) ('A' + correct));
        }

        public boolean isRightIndex(int i) {
            if (type == MULTI && correctArr != null) {
                for (int c : correctArr) if (c == i) return true;
                return false;
            }
            return i == correct;
        }

        public boolean isRightPick(boolean[] picked) {
            if (type == MULTI && correctArr != null) {
                for (int i = 0; i < picked.length; i++) {
                    boolean want = false;
                    for (int c : correctArr) if (c == i) want = true;
                    if (picked[i] != want) return false;
                }
                return true;
            }
            return false;
        }

        public Q(String s, String[] o, int c, String a) {
            stem = s; options = o; correct = c; analysis = a;
        }

        public Q(String s, String[] o, int c, String a, String kid, String level, String extend) {
            stem = s; options = o; correct = c; analysis = a;
            this.kid = kid; this.level = level; this.extend = extend;
        }
    }

    public static final List<Q> QUESTIONS = new ArrayList<Q>();

    static {
        QUESTIONS.add(new Q("若 x² - 5x + 6 = 0，则 x₁ + x₂ 的值为？",
                new String[]{"A. 3", "B. 5", "C. 6", "D. -5"}, 1,
                "由韦达定理 x₁+x₂ = -b/a = 5，选 B。"));
        QUESTIONS.add(new Q("计算 3/4 + 5/6 的结果是？",
                new String[]{"A. 8/10", "B. 19/12", "C. 5/4", "D. 1"}, 1,
                "通分为 9/12 + 10/12 = 19/12，选 B。"));
        QUESTIONS.add(new Q("二次函数 y = x² - 4x + 3 的对称轴是？",
                new String[]{"A. x = -2", "B. x = 2", "C. x = 4", "D. x = -4"}, 1,
                "对称轴 x = -b/(2a) = 4/2 = 2，选 B。"));
        QUESTIONS.add(new Q("下列各式中，与 2x(x-3) 相等的是？",
                new String[]{"A. 2x² - 3", "B. 2x² - 6x", "C. 2x² + 6x", "D. x² - 6x"}, 1,
                "展开 2x(x-3) = 2x² - 6x，选 B。"));
        QUESTIONS.add(new Q("若 a:b = 2:3，且 a+b = 15，则 a 的值为？",
                new String[]{"A. 5", "B. 6", "C. 9", "D. 10"}, 1,
                "设 a=2k，b=3k，则 5k=15，k=3，a=6，选 B。"));
    }


    // ---------------- 作业 / 班级 ---------------- //
    public static class Klass {
        public String id, name, grade, school;
        public int students;
        public Klass(String id, String name, String grade, String school, int students) {
            this.id = id; this.name = name; this.grade = grade; this.school = school; this.students = students;
        }
    }

    public static final List<Klass> CLASSES = new ArrayList<Klass>();

    static {
        CLASSES.add(new Klass("1", "八年级 3 班", "八年级", "实验中学", 42));
        CLASSES.add(new Klass("2", "八年级 5 班", "八年级", "实验中学", 45));
    }

    /** status: 0 待提交、1 已提交待批改、2 已批改 */
    public static class Hw {
        public String id, subject, teacher, title, deadline, scope;
        public int total, status, correct, wrong;

        public Hw(String id, String subject, String teacher, String title, String scope,
                  String deadline, int total, int status, int correct, int wrong) {
            this.id = id; this.subject = subject; this.teacher = teacher; this.title = title;
            this.scope = scope; this.deadline = deadline; this.total = total;
            this.status = status; this.correct = correct; this.wrong = wrong;
        }

        public String statusText() {
            if (status == 0) return "待提交";
            if (status == 1) return "已提交 · 待批改";
            return "已批改";
        }
    }

    public static final List<Hw> HOMEWORKS = new ArrayList<Hw>();

    static {
        HOMEWORKS.add(new Hw("hw1", "数学", "王老师", "全等三角形判定专项",
                "八上 · 第 12 章 全等三角形", "今天 20:00 截止", 8, 0, 0, 0));
        HOMEWORKS.add(new Hw("hw2", "语文", "李老师", "《三峡》原文与实词默写",
                "八上 · 第 3 单元 文言文", "明天 18:00 截止", 10, 0, 0, 0));
        HOMEWORKS.add(new Hw("hw3", "英语", "张老师", "Unit 1 核心词汇听写",
                "八上 · 24 个核心词", "11-24 20:00 截止", 24, 2, 21, 3));
        HOMEWORKS.add(new Hw("hw4", "物理", "陈老师", "密度测量实验报告",
                "八上 · 第 6 章 质量与密度", "11-23 20:00 截止", 6, 1, 0, 0));
    }

    /** 首页 AI 卡片文案 */
    public static final String[] AI_TIPS = {
            "错题里「压强」出现 2 次，建议先看一遍液体压强 p = ρgh 的适用条件",
            "已为你整理 4 道错题的同类变式题，随时可以开练",
    };

    /** AI 答疑的本地知识库（关键词 → 回复） */
    public static String aiReply(String q) {
        if (q == null) q = "";
        // 1) 先命中知识点库：直接给讲解 + 例题 + 举一反三
        for (Knowledge k : Knowledge.ALL) {
            boolean hit = q.contains(k.title);
            if (!hit && k.tags != null) {
                for (String tag : k.tags.split("、")) {
                    String t = tag.replace("/", "").trim();
                    if (t.length() >= 2 && q.contains(t)) { hit = true; break; }
                }
            }
            if (hit) {
                return "【" + k.subject + " · " + k.title + "】（" + k.level + "）\n" + k.intro
                        + "\n\n■ 讲解\n" + k.teach
                        + "\n\n■ 例题\n" + k.example
                        + "\n\n■ 解析\n" + k.exSolve
                        + "\n\n■ 举一反三\n" + k.extend
                        + "\n\n■ 易错点\n" + k.mistakes
                        + "\n\n想让我出一道新变式题考考你吗？直接把答案发我就行。";
            }
        }
        if (q.contains("韦达") || q.contains("两根")) {
            return "韦达定理：对一元二次方程 ax²+bx+c=0（a≠0），两根满足\n\nx₁ + x₂ = -b/a\nx₁·x₂ = c/a\n\n以 x²-5x+6=0 为例，a=1、b=-5、c=6，所以两根之和为 5，两根之积为 6。\n\n小提示：先判断判别式 Δ=b²-4ac，确认有实数根再套用公式。";
        }
        if (q.contains("函数") || q.contains("二次")) {
            return "二次函数 y = ax²+bx+c 的三个关键点：\n\n1. 开口方向看 a 的正负；\n2. 对称轴 x = -b/(2a)；\n3. 顶点坐标 (-b/(2a)，(4ac-b²)/(4a))。\n\n拿 y = x²-4x+3 来说，a=1、b=-4，对称轴是 x=2，顶点为 (2, -1)。";
        }
        if (q.contains("作文") || q.contains("写作")) {
            return "作文提分三步：\n\n① 立意：先用一句话写出中心，再想 2 个支撑素材；\n② 结构：开头点题 → 3 段论证（每段一个分论点+事例）→ 结尾升华；\n③ 语言：把“很好”换成具体描写，多用动作与细节。\n\n如果你把题目发我，我可以帮你列一个提纲。";
        }
        if (q.contains("英语") || q.contains("时态") || q.contains("finish")) {
            return "现在完成时 = have/has + 过去分词，表示“过去发生、对现在有影响”。\n\n标志词：already、yet、ever、never、just、since、for。\n\n例句：He has finished his homework already.（他已经写完作业了，所以现在可以出去玩。）\n注意主语第三人称单数用 has。";
        }
        if (q.contains("分数") || q.contains("通分")) {
            return "分数加减的关键是通分：\n\n1. 找分母的最小公倍数（3/4 + 5/6 → 12）；\n2. 分子同比例放大（9/12 + 10/12）；\n3. 相加后约分（19/12 已最简）。\n\n记住：结果能约分一定要约到最简分数。";
        }
        return "我是小笨AI，可以帮你：\n\n· 讲清楚一道题的完整思路\n· 出一道同类变式题练手\n· 总结知识点与易错点\n\n你可以把题目拍照、或者直接把题干打出来，我一步步带你推。\n\n（当前离线版：回答来自内置初二知识库，未接入云端大模型）";
    }
}
