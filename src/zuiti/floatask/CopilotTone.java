package zuiti.floatask;

import android.content.Context;

/**
 * 定调数据：场景(跟谁聊) × 方向(要干什么) × 风格(什么腔调) × 火力(多狠/多甜)。
 * 场景=人绑一次永久记在 SharedPreferences；火力杆双极：0最收 2=正常 4最放。
 * 设计稿与四层模型见 skill wechat-reply-copilot。
 */
public final class CopilotTone {

    public static final String[] STYLES = {"风趣", "冷静", "睿智", "温暖", "狠话"};

    public static final class Scene {
        public final String key, label, icon, meter, toneLine, defStyle;
        public final String[] levels, dirs;
        public final boolean hot;

        Scene(String key, String label, String icon, String meter, String toneLine,
              String defStyle, String[] levels, String[] dirs, boolean hot) {
            this.key = key; this.label = label; this.icon = icon; this.meter = meter;
            this.toneLine = toneLine; this.defStyle = defStyle;
            this.levels = levels; this.dirs = dirs; this.hot = hot;
        }

        public boolean hasDir(String d) {
            for (String x : dirs) if (x.equals(d)) return true;
            return false;
        }
    }

    public static final Scene[] SCENES = {
        new Scene("kehu", "客户", "🤝", "熟络档",
            "熟络档：往右=更近更讲义气拍胸口，往左=更正式见外。",
            "睿智",
            new String[]{"公事公办", "客气", "正常", "熟络", "称兄道弟"},
            new String[]{"促成交易", "催款", "挖需求", "破冰搭话", "化解价格异议", "委婉回绝", "长线养熟"},
            false),
        new Scene("duijia", "对家", "⚓", "熟络档",
            "熟络档：往右=更近更讲义气，往左=更正式见外。对家=船代/货代/供应商。",
            "冷静",
            new String[]{"公事公办", "客气", "正常", "熟络", "称兄道弟"},
            new String[]{"询价压价", "催办盯进度", "救火", "寒暄客套", "回绝留退路"},
            false),
        new Scene("pengyou", "好朋友", "🍻", "互怼档",
            "互怼档：往右=更放更脏更没边界，往左=更文明。",
            "风趣",
            new String[]{"文明", "微讽", "正常", "开怼", "脏话连篇"},
            new String[]{"插科打诨", "约局", "交心安慰", "救火", "有求于他", "婉拒约局"},
            false),
        new Scene("jiaren", "家人", "🏡", "贴心档",
            "贴心档：往右=更亲更腻掏心窝，往左=更客气见外。",
            "温暖",
            new String[]{"见外", "客气", "正常", "撒娇", "掏心窝"},
            new String[]{"报平安", "关心问候", "顺着劝", "解释辩解", "节日祝福", "有事相求", "委婉回绝"},
            false),
        new Scene("nvyou", "追求对象", "❤️", "爱意档",
            "爱意档：往右=更直白更浓，往左=更含蓄收敛。",
            "温暖",
            new String[]{"含蓄", "暗示", "正常", "明示", "火力全开"},
            new String[]{"聊骚", "争取机会", "延续话题", "完美收场", "救火哄人", "表白摊牌"},
            false),
        new Scene("laopo", "老婆", "💍", "爱意档",
            "爱意档：往右=更浓更宠，往左=更收敛。",
            "温暖",
            new String[]{"含蓄", "暗示", "正常", "明示", "火力全开"},
            new String[]{"哄人救火", "关心报备", "制造惊喜", "日常闲扯", "约安排", "讲道理"},
            false),
        new Scene("zhichang", "同事上级", "💼", "分寸档",
            "分寸档：往右=更熟更敢说话，往左=更恭敬收敛。",
            "睿智",
            new String[]{"恭敬", "得体", "正常", "熟稔", "拍桌子"},
            new String[]{"汇报进展", "请假", "谈资源待遇", "接活表态", "婉拒加活", "对接协作", "一起吐槽"},
            false),
        new Scene("qunliao", "群聊", "🎤", "存在感档",
            "存在感档：往右=更活跃抢风头，往左=潜水。",
            "风趣",
            new String[]{"潜水", "偶尔接话", "正常", "活跃", "抢沙发"},
            new String[]{"问候", "报备近况", "红包接话", "接话聊", "潜水围观"},
            false),
        new Scene("wangyou", "网友", "🎵", "嘴欠档",
            "嘴欠档：往右=更损更梗更毒舌，往左=更客气。抖音/网友评论区专用：接梗、搞对立（站一队引评论区吵起来）、嘲讽、抬杠、补刀。",
            "风趣",
            new String[]{"礼貌", "玩笑", "正常", "嘲讽", "毒舌"},
            new String[]{"接梗", "调侃", "搞对立", "嘲讽", "抬杠", "补刀", "化解杠精"},
            false),
        new Scene("zash", "杂项", "📦", "直答档",
            "直答档：往右=更直接硬气，往左=更绕更软。外卖快递物业陌生号用这个。",
            "冷静",
            new String[]{"绕弯", "简短", "正常", "直接", "硬气"},
            new String[]{"简短直答", "试探是谁", "换名片", "委婉打发"},
            false),
        new Scene("huoli", "火力全开", "🔥", "吵架档",
            "吵架档：往右=火力全开有多难听说多难说，往左=熄火递台阶。吵架怼人专用。",
            "狠话",
            new String[]{"熄火讲和", "压着火", "正常", "开怼", "核级"},
            new String[]{"怼回去", "讲道理摆事实", "翻旧账", "服软收场"},
            true),
    };

    public static Scene byKey(String k) {
        if (k != null) for (Scene s : SCENES) if (s.key.equals(k)) return s;
        return SCENES[0];
    }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
    }

    public static String sceneKey(Context c) { return prefs(c).getString("tone_scene", "kehu"); }
    public static void setSceneKey(Context c, String k) { prefs(c).edit().putString("tone_scene", k).apply(); }

    public static String dir(Context c) {
        Scene s = byKey(sceneKey(c));
        String d = prefs(c).getString("tone_dir", s.dirs[0]);
        return s.hasDir(d) ? d : s.dirs[0];
    }
    public static void setDir(Context c, String d) { prefs(c).edit().putString("tone_dir", d).apply(); }

    public static String style(Context c) {
        Scene s = byKey(sceneKey(c));
        String st = prefs(c).getString("tone_style", s.defStyle);
        for (String x : STYLES) if (x.equals(st)) return st;
        return s.defStyle;
    }
    public static void setStyle(Context c, String st) { prefs(c).edit().putString("tone_style", st).apply(); }

    public static int level(Context c) {
        int lv = prefs(c).getInt("tone_level_" + sceneKey(c), 2);
        return Math.max(0, Math.min(4, lv));
    }
    public static void setLevel(Context c, int lv) {
        prefs(c).edit().putInt("tone_level_" + sceneKey(c), Math.max(0, Math.min(4, lv))).apply();
    }

    public static boolean esc(Context c) { return prefs(c).getBoolean("tone_esc", false); }
    public static void setEsc(Context c, boolean on) { prefs(c).edit().putBoolean("tone_esc", on).apply(); }

    public static boolean open(Context c) { return prefs(c).getBoolean("tone_open", false); }
    public static void setOpen(Context c, boolean o) { prefs(c).edit().putBoolean("tone_open", o).apply(); }

    /** 拼给 8080 的 system prompt：四层定调全在这。 */
    public static String systemPrompt(Context c) {
        Scene s = byKey(sceneKey(c));
        int lv = level(c);
        StringBuilder sb = new StringBuilder();
        sb.append("你是Big哥的微信嘴替：看着他发来的聊天截图或文字，替他说出回复。")
          .append("要求：口语、像真人发微信、短句、接得上对方的话，不解释、不客套、不复读原话。\n");
        sb.append("定调——场景：").append(s.label)
          .append("；").append(s.meter).append("火力档=").append(s.levels[lv])
          .append("（0最收，2=正常，4最放）；这条回复的方向：").append(dir(c))
          .append("；风格：").append(style(c)).append("。\n");
        sb.append(s.toneLine).append("\n");
        if (s.hot) sb.append("现在是吵架/怼人模式：火力档压过礼貌，往右有多狠写多狠。\n");
        return sb.toString();
    }

    /** 矩阵生成 system prompt：场景+风格+档位语义，不定死单个方向/档。 */
    public static String matrixSystemPrompt(Context c) {
        Scene s = byKey(sceneKey(c));
        StringBuilder sb = new StringBuilder();
        sb.append("你是Big哥的微信嘴替：看着他发来的聊天截图或文字，替他说出回复。")
          .append("要求：口语、像真人发微信、短句、接得上对方的话，不解释、不客套、不复读原话。\n");
        sb.append("定调——场景：").append(s.label).append("；").append(s.meter)
          .append("（0=").append(s.levels[0]).append(" 1=").append(s.levels[1])
          .append(" 2=").append(s.levels[2]).append(" 3=").append(s.levels[3])
          .append(" 4=").append(s.levels[4]).append("，2=中性基准）；风格：").append(style(c)).append("。\n");
        sb.append(s.toneLine).append("\n");
        if (s.hot) sb.append("吵架/怼人模式：火力档压过礼貌，越往右越狠。\n");
        return sb.toString();
    }

    /** 矩阵指令（拼在用户输入后面）：意图分析行 + 方向×档位全矩阵。 */
    public static String matrixInstructions(Context c) {
        Scene s = byKey(sceneKey(c));
        StringBuilder sb = new StringBuilder();
        sb.append("先输出一行意图分析：以「识别：」开头，25字内说清对方是什么意思、带什么情绪、这球怎么接。\n");
        sb.append("再输出候选矩阵，每行一条，格式：方向|档位|候选1 / 候选2 / 候选3\n");
        sb.append("方向共").append(s.dirs.length).append("个：").append(String.join("、", s.dirs)).append("\n");
        sb.append("档位：0=").append(s.levels[0]).append(" 1=").append(s.levels[1])
          .append(" 2=").append(s.levels[2]).append(" 3=").append(s.levels[3])
          .append(" 4=").append(s.levels[4]).append("\n");
        sb.append("每个方向×每个档位都要一行，共").append(s.dirs.length * 5)
          .append("行，不要跳行不要编号不要多余解释。每格3条按长度分档：候选1=短（一句话、自由发挥）、候选2=中等（50字上下）、候选3=长（写足80-100字，别省字）——长度必须拉开，别全是短句；三条都要口语、接得上话。\n");
        return sb.toString();
    }
}