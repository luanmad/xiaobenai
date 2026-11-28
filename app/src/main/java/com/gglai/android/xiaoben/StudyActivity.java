package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 背诵/听写/写作工具页：真实初二（八年级上）词汇、古诗文、词语表与写作要点。 */
public class StudyActivity extends BaseActivity {

    public static final String MODE_WORD = "words";
    public static final String MODE_POEM = "poems";
    public static final String MODE_DICT = "dictation";
    public static final String MODE_WRITE = "writing";

    private int revealed = 0;
    private TextView counter;

    // ---- 人教版八年级上核心词汇：单词 / 音标 / 释义 / 例句 ----
    private static final String[][] WORDS = {
            {"anyone", "ˈeniwʌn", "任何人", "Anyone can join the club."},
            {"wonder", "ˈwʌndər", "想知道；奇迹", "I wonder why he is late."},
            {"few", "fjuː", "很少的", "Few students passed the test."},
            {"quite a few", "kwaɪt ə fjuː", "相当多", "Quite a few people came."},
            {"most", "moʊst", "大多数", "Most of us like PE."},
            {"something", "ˈsʌmθɪŋ", "某事", "Something is wrong with my bike."},
            {"nothing", "ˈnʌθɪŋ", "没有什么", "There is nothing in the box."},
            {"everyone", "ˈevriwʌn", "每人", "Everyone was tired."},
            {"myself", "maɪˈself", "我自己", "I made it myself."},
            {"yourself", "jɔːrˈself", "你自己", "Help yourself to some fish."},
            {"hardly", "ˈhɑːrdli", "几乎不", "I hardly ever watch TV."},
            {"hardly ever", "ˈhɑːrdli ˈevər", "几乎从不", "She hardly ever eats meat."},
            {"once", "wʌns", "一次", "I go swimming once a week."},
            {"twice", "twaɪs", "两次", "He reads English twice a day."},
            {"Internet", "ˈɪntərnet", "互联网", "shop on the Internet 网购"},
            {"program", "ˈproʊɡræm", "节目", "a TV program 电视节目"},
            {"full", "fʊl", "满的", "be full of 充满"},
            {"swing", "swɪŋ", "摆动；秋千", "swing dance 摇摆舞"},
            {"maybe", "ˈmeɪbi", "也许", "Maybe he is at home."},
            {"least", "liːst", "最少", "at least 至少"},
            {"junk", "dʒʌŋk", "垃圾", "junk food 垃圾食品"},
            {"coffee", "ˈkɔːfi", "咖啡", "a cup of coffee 一杯咖啡"},
            {"health", "helθ", "健康", "in good health 身体健康"},
            {"result", "rɪˈzʌlt", "结果", "as a result 结果"},
            {"percent", "pərˈsent", "百分之……", "ninety percent 百分之九十"},
            {"online", "ˌɑːnˈlaɪn", "在线的", "shop online 网购"},
            {"television", "ˈtelɪvɪʒn", "电视", "watch television 看电视"},
            {"although", "ɔːlˈðoʊ", "虽然，尽管", "Although it rained, we went out."},
            {"through", "θruː", "以，凭借；穿过", "through the Internet 通过网络"},
            {"mind", "maɪnd", "介意；头脑", "Would you mind opening the window?"},
            {"body", "ˈbɑːdi", "身体", "body language 肢体语言"},
            {"such as", "sʌtʃ æz", "例如", "hobbies such as reading 例如阅读"},
            {"together", "təˈɡeðər", "一起", "work together 合作"},
            {"die", "daɪ", "死亡", "die of illness 死于疾病"},
            {"dentist", "ˈdentɪst", "牙医", "see a dentist 看牙医"},
            {"magazine", "ˈmæɡəziːn", "杂志", "a sports magazine 体育杂志"},
            {"however", "haʊˈevər", "然而", "However, he still tried."},
            {"than", "ðæn", "比", "taller than me 比我高"},
            {"almost", "ˈɔːlmoʊst", "几乎", "almost every day 几乎每天"},
            {"none", "nʌn", "没有一个", "None of them agreed."},
            {"less", "les", "更少的", "less than 少于"},
            {"point", "pɔɪnt", "要点；分数", "get two points 得两分"},
            {"outgoing", "ˈaʊtɡoʊɪŋ", "外向的", "She is more outgoing than me."},
            {"both", "boʊθ", "两者都", "Both of us like music."},
            {"better", "ˈbetər", "更好的", "do better in math 数学更好"},
            {"loudly", "ˈlaʊdli", "大声地", "speak loudly 大声说话"},
            {"quietly", "ˈkwaɪətli", "安静地", "walk in quietly 静静走进"},
            {"hard-working", "ˌhɑːrd ˈwɜːrkɪŋ", "勤奋的", "a hard-working student"},
            {"competition", "ˌkɑːmpəˈtɪʃn", "比赛", "win the competition 赢得比赛"},
            {"fantastic", "fænˈtæstɪk", "极好的", "a fantastic trip 一次精彩的旅行"},
            {"which", "wɪtʃ", "哪一个", "Which is better, A or B?"},
            {"clearly", "ˈklɪrli", "清楚地", "speak clearly 说清楚"},
            {"win", "wɪn", "赢", "win the game 赢得比赛"},
            {"talented", "ˈtæləntɪd", "有才能的", "be talented in music 有音乐天赋"},
            {"care", "ker", "关心；在乎", "care about 关心"},
            {"reach", "riːtʃ", "伸手；到达", "reach for 伸手去拿"},
            {"heart", "hɑːrt", "心脏", "learn by heart 用心记住"},
            {"touch", "tʌtʃ", "触摸；感动", "be touched by 被……感动"},
            {"share", "ʃer", "分享", "share with friends 与朋友分享"},
            {"similar", "ˈsɪmələr", "相似的", "be similar to 与……相似"},
            {"necessary", "ˈnesəseri", "必要的", "It is necessary to practise."},
            {"grade", "ɡreɪd", "年级；成绩", "get good grades 取得好成绩"},
            {"information", "ˌɪnfərˈmeɪʃn", "信息", "get information 获取信息"},
            {"decide", "dɪˈsaɪd", "决定", "decide to do sth. 决定做某事"},
            {"difference", "ˈdɪfrəns", "差别", "make a difference 产生影响"},
            {"activity", "ækˈtɪvəti", "活动", "outdoor activities 户外活动"},
            {"enough", "ɪˈnʌf", "足够的", "old enough to decide 足够大可以做决定"},
            {"keep", "kiːp", "保持", "keep healthy 保持健康"},
            {"laugh", "lɑːf", "笑", "laugh at 嘲笑"}
    };

    // ---- 八年级上必背古诗文：篇目 / 原文 / 考点 ----
    private static final String[][] POEMS = {
            {"《野望》王绩", "东皋薄暮望，徙倚欲何依。\n树树皆秋色，山山唯落晖。\n牧人驱犊返，猎马带禽归。\n相顾无相识，长歌怀采薇。", "名句：树树皆秋色，山山唯落晖。\n情感：借秋景写孤寂，暗含归隐之意。"},
            {"《黄鹤楼》崔颢", "昔人已乘黄鹤去，此地空余黄鹤楼。\n黄鹤一去不复返，白云千载空悠悠。\n晴川历历汉阳树，芳草萋萋鹦鹉洲。\n日暮乡关何处是？烟波江上使人愁。", "名句：日暮乡关何处是？烟波江上使人愁。\n情感：由景及情，抒漂泊思乡之愁。"},
            {"《使至塞上》王维", "单车欲问边，属国过居延。\n征蓬出汉塞，归雁入胡天。\n大漠孤烟直，长河落日圆。\n萧关逢候骑，都护在燕然。", "名句：大漠孤烟直，长河落日圆。\n赏析：以「直」「圆」写边塞壮阔，画面感极强。"},
            {"《渡荆门送别》李白", "渡远荆门外，来从楚国游。\n山随平野尽，江入大荒流。\n月下飞天镜，云生结海楼。\n仍怜故乡水，万里送行舟。", "名句：山随平野尽，江入大荒流。\n情感：写景壮阔，尾联借故乡水抒思乡之情。"},
            {"《钱塘湖春行》白居易", "孤山寺北贾亭西，水面初平云脚低。\n几处早莺争暖树，谁家新燕啄春泥。\n乱花渐欲迷人眼，浅草才能没马蹄。\n最爱湖东行不足，绿杨阴里白沙堤。", "名句：几处早莺争暖树，谁家新燕啄春泥。\n手法：以「早莺」「新燕」写早春生机。"},
            {"《庭中有奇树》", "庭中有奇树，绿叶发华滋。\n攀条折其荣，将以遗所思。\n馨香盈怀袖，路远莫致之。\n此物何足贵，但感别经时。", "情感：借折花寄远，抒相思与离别之久。"},
            {"《龟虽寿》曹操", "神龟虽寿，犹有竟时。\n腾蛇乘雾，终为土灰。\n老骥伏枥，志在千里。\n烈士暮年，壮心不已。\n盈缩之期，不但在天。\n养怡之福，可得永年。", "名句：老骥伏枥，志在千里；烈士暮年，壮心不已。\n情感：老当益壮的进取精神。"},
            {"《三峡》（节选）郦道元", "自三峡七百里中，两岸连山，略无阙处。重岩叠嶂，隐天蔽日，自非亭午夜分，不见曦月。\n至于夏水襄陵，沿溯阻绝。或王命急宣，有时朝发白帝，暮到江陵，其间千二百里，虽乘奔御风，不以疾也。", "考点：「阙」通「缺」；「虽」译为「即使」；「奔」指飞奔的马。\n写法：先山后水，用夸张侧面写山高水急。"},
            {"《梁甫行》曹植", "八方各异气，千里殊风雨。\n剧哉边海民，寄身于草野。\n妻子象禽兽，行止依林阻。\n柴门何萧条，狐兔翔我宇。", "名句：柴门何萧条，狐兔翔我宇。\n情感：写边海百姓的困苦，寄寓悲悯。"},
            {"《赠从弟（其二）》刘桢", "亭亭山上松，瑟瑟谷中风。\n风声一何盛，松枝一何劲。\n冰霜正惨凄，终岁常端正。\n岂不罹凝寒？松柏有本性。", "名句：岂不罹凝寒？松柏有本性。\n手法：以松柏喻坚贞，托物言志。"},
            {"《饮酒（其五）》陶渊明", "结庐在人境，而无车马喧。\n问君何能尔？心远地自偏。\n采菊东篱下，悠然见南山。\n山气日夕佳，飞鸟相与还。\n此中有真意，欲辨已忘言。", "名句：采菊东篱下，悠然见南山。\n考点：「见」读 jiàn，无意中看见，写闲适心境。"},
            {"《春望》杜甫", "国破山河在，城春草木深。\n感时花溅泪，恨别鸟惊心。\n烽火连三月，家书抵万金。\n白头搔更短，浑欲不胜簪。", "名句：烽火连三月，家书抵万金。\n情感：忧国伤时、思家念亲。"}
    };

    // ---- 八年级上词语表：词语 / 拼音 / 释义 ----
    private static final String[][] DICT = {
            {"溃退", "kuì tuì", "（军队）败退"},
            {"督战", "dū zhàn", "监督作战"},
            {"业已", "yè yǐ", "已经"},
            {"摧枯拉朽", "cuī kū lā xiǔ", "比喻迅速摧毁腐朽势力"},
            {"锐不可当", "ruì bù kě dāng", "气势旺盛，不可阻挡"},
            {"屏息敛声", "bǐng xī liǎn shēng", "抑制呼吸和声音"},
            {"眼花缭乱", "yǎn huā liáo luàn", "眼睛看见复杂纷繁的东西而感到迷乱"},
            {"一丝不苟", "yī sī bù gǒu", "连最细微的地方也不马虎"},
            {"殚精竭虑", "dān jīng jié lǜ", "用尽精力，费尽心思"},
            {"深恶痛疾", "shēn wù tòng jí", "厌恶、痛恨到极点"},
            {"油光可鉴", "yóu guāng kě jiàn", "形容非常光亮润泽"},
            {"抑扬顿挫", "yì yáng dùn cuò", "声音高低起伏和停顿转折"},
            {"正襟危坐", "zhèng jīn wēi zuò", "整理好衣襟端端正正地坐着"},
            {"诚惶诚恐", "chéng huáng chéng kǒng", "形容小心谨慎以至于害怕不安"},
            {"藏污纳垢", "cáng wū nà gòu", "比喻包容坏人坏事"},
            {"鹤立鸡群", "hè lì jī qún", "比喻才能或仪表在一群人里显得突出"},
            {"和颜悦色", "hé yán yuè sè", "脸色和蔼喜悦"},
            {"触目伤怀", "chù mù shāng huái", "看到某种情况而内心伤悲"},
            {"情郁于中", "qíng yù yú zhōng", "感情积聚在心里"},
            {"张目结舌", "zhāng mù jié shé", "瞪着眼说不出话"},
            {"阻遏", "zǔ è", "阻止"},
            {"惨绝人寰", "cǎn jué rén huán", "人世上还没有过的悲惨"},
            {"振聋发聩", "zhèn lóng fā kuì", "比喻用语言文字唤醒糊涂的人"},
            {"白手起家", "bái shǒu qǐ jiā", "空手创立家业"},
            {"兀兀穷年", "wù wù qióng nián", "一年到头勤奋不懈"},
            {"迥乎不同", "jiǒng hū bù tóng", "很不一样"},
            {"气冲斗牛", "qì chōng dǒu niú", "形容气势极盛"},
            {"沥尽心血", "lì jìn xīn xuè", "费尽心思和精力"},
            {"潜心贯注", "qián xīn guàn zhù", "用心专注"},
            {"心会神凝", "xīn huì shén níng", "心思专注，精神集中"},
            {"慷慨淋漓", "kāng kǎi lín lí", "情绪激昂，表达充分"},
            {"群蚁排衙", "qún yǐ pái yá", "形容字迹工整密集"},
            {"大庭广众", "dà tíng guǎng zhòng", "人多的公开场合"},
            {"惟妙惟肖", "wéi miào wéi xiào", "形容描摹得非常逼真"},
            {"巧妙绝伦", "qiǎo miào jué lún", "精巧美妙，没有能比的"},
            {"因地制宜", "yīn dì zhì yí", "根据各地情况制定办法"},
            {"自出心裁", "zì chū xīn cái", "独创一格，与众不同"},
            {"重峦叠嶂", "chóng luán dié zhàng", "重重叠叠的山峰"},
            {"络绎不绝", "luò yì bù jué", "前后相接，连续不断"},
            {"摩肩接踵", "mó jiān jiē zhǒng", "肩碰肩脚碰脚，形容人多"}
    };

    // ---- 写作要点：标题 / 内容 ----
    private static final String[][] WRITE = {
            {"审题与立意（5 分钟定生死）", "① 圈出题目中的限制词（时间、地点、对象、数量）；② 用一句话写出中心，必须能回答「我想让读者记住什么」；③ 中心句要具体，忌「我很感动」这类空话，改成「那双手上的冻疮，让我第一次懂了什么叫心疼」。"},
            {"结构：三段式最稳", "开头点题（1 段，3—4 行）→ 主体 2—3 段，每段一个小事件或一个角度 → 结尾升华（1 段，回扣标题）。\n主体段落内部用「起因—动作—感受」推进，避免流水账。"},
            {"细节：把 5 秒放慢成 5 行", "把一个瞬间拆成动作、神态、声音、触感。\n例：把「他很紧张地交卷」写成「他的手指在卷角上捏出折痕，喉结动了一下，才把纸推过去」。\n全程不写「紧张」二字，读者却能感到紧张。"},
            {"开头与结尾：不套模板", "开头直接入事，别写「在我的记忆长河中」；用一个动作、一个声音、一个画面开场最抓人。\n结尾回到开头的意象，形成呼应，比喊口号更有力。"},
            {"评分标准（50 分制参考）", "内容 20：切题、中心明确、材料具体；\n表达 20：结构完整、详略得当、语言通顺；\n发展 10：细节生动、有真情实感、有独特视角。\n扣分点：错别字（每 3 个扣 1 分）、字数不足、卷面涂改严重。"},
            {"素材库：八上写人记事 10 个真实切口", "① 一次被误解后的解释；② 第一次独自坐地铁；③ 体育课上被落在最后；④ 妈妈藏在书包里的字条；⑤ 公交车上老人让座；⑥ 考试失利后老师只说了一句话；⑦ 和同桌的一次冷战与和解；⑧ 暴雨中陌生人的一把伞；⑨ 爷爷的老式收音机；⑩ 搬家时翻出的旧照片。\n每篇只选一个切口，写透，不铺开。"},
            {"半命题作文怎么补题", "① 补题要小：把「____的力量」补成「一碗热汤的力量」，比「母爱的力量」更容易写具体。\n② 补题要能出画面：选一个能看见、能听见的词。\n③ 补完题先在草稿上写一句中心，再动笔。"},
            {"考场时间分配（40 分钟一篇）", "审题立意 5 分钟 → 列提纲 5 分钟 → 写作 25 分钟 → 检查 5 分钟。\n检查顺序：错别字 → 标点 → 首尾是否点题 → 有无一段超过 8 行。"}
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        String mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = MODE_WORD;

        LinearLayout root = root();
        String title;
        String[][] data;
        String hint;
        if (MODE_POEM.equals(mode)) {
            title = "古诗文背诵"; data = POEMS; hint = "点卡片看原文与考点，先默背再看";
        } else if (MODE_DICT.equals(mode)) {
            title = "词语听写"; data = DICT; hint = "点卡片看拼音与释义，可用纸笔默写后对照";
        } else if (MODE_WRITE.equals(mode)) {
            title = "作文提分要点"; data = WRITE; hint = "点卡片展开方法，写前先过一遍";
        } else {
            title = "单词背诵"; data = WORDS; hint = "点卡片看音标、中文与例句，先自测再看";
        }
        String key = MODE_POEM.equals(mode) ? "poems" : (MODE_DICT.equals(mode) ? "dictation"
                : (MODE_WRITE.equals(mode) ? "writing" : "words"));
        data = Store.studyRows(this, key, data);
        header(root, title, null, null);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        LinearLayout top = Ui.card(this);
        top.addView(Ui.strong(this, hint, 13, Ui.TXT));
        top.addView(Ui.spacer(this, 8));
        LinearLayout tr = Ui.row(this);
        counter = Ui.tv(this, "已展开 0/" + data.length, 11, Ui.SUB);
        tr.addView(counter, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView all = Ui.text(this, "全部展开", 11, Ui.PRI, true);
        tr.addView(all);
        top.addView(tr);
        p.addView(top);
        p.addView(Ui.spacer(this, 12));

        for (int i = 0; i < data.length; i++) {
            p.addView(card(data[i], mode, data.length));
            p.addView(Ui.spacer(this, 10));
        }

        final TextView fc = counter;
        final int total = data.length;
        all.setOnClickListener(v -> {
            for (int i = 0; i < p.getChildCount(); i++) {
                View c = p.getChildAt(i);
                if (c.getTag() instanceof Object[]) {
                    Object[] tag = (Object[]) c.getTag();
                    TextView bodyv = (TextView) tag[1];
                    if (bodyv.getVisibility() != View.VISIBLE) {
                        bodyv.setVisibility(View.VISIBLE);
                        tag[0] = Boolean.TRUE;
                        revealed++;
                    }
                }
            }
            fc.setText("已展开 " + Math.min(revealed, total) + "/" + total);
        });

        sv.addView(p);
        root.addView(sv);
    }

    private LinearLayout card(final String[] row, String mode, final int total) {
        final LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        LinearLayout nameCol = Ui.col(this);
        if (MODE_WORD.equals(mode)) {
            LinearLayout wr = Ui.row(this);
            wr.addView(Ui.strong(this, row[0], 16, Ui.TXT));
            wr.addView(Ui.hspacer(this, 8));
            wr.addView(Ui.tv(this, "/" + row[1] + "/", 12, 0xFF7A8494));
            wr.setGravity(android.view.Gravity.CENTER_VERTICAL);
            nameCol.addView(wr);
        } else {
            nameCol.addView(Ui.strong(this, row[0], 15, Ui.TXT));
        }
        h.addView(nameCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView arrow = Ui.tv(this, "展开 ⌄", 11, Ui.PRI);
        h.addView(arrow);
        card.addView(h);

        final TextView body = Ui.tv(this, "", 13, 0xFF41464F);
        body.setLineSpacing(dp(6), 1f);
        if (MODE_POEM.equals(mode)) {
            body.setText(row[1] + "\n\n" + row[2]);
        } else if (MODE_DICT.equals(mode)) {
            body.setText(row[1] + "　" + row[2]);
        } else if (MODE_WRITE.equals(mode)) {
            body.setText(row[1]);
        } else {
            body.setText(row[2] + "\n" + row[3]);
        }
        body.setVisibility(View.GONE);
        card.addView(Ui.spacer(this, 8));
        card.addView(body);

        final Object[] tag = new Object[]{Boolean.FALSE, body, arrow};
        card.setTag(tag);
        card.setClickable(true);
        card.setOnClickListener(v -> {
            boolean open = Boolean.TRUE.equals(tag[0]);
            tag[0] = !open;
            body.setVisibility(open ? View.GONE : View.VISIBLE);
            arrow.setText(open ? "展开 ⌄" : "收起 ⌃");
            if (!open) revealed++;
            counter.setText("已展开 " + Math.min(revealed, total) + "/" + total);
        });
        return card;
    }
}
