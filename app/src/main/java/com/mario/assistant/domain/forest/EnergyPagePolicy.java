package com.mario.assistant.domain.forest;

import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.RoiGeometry;
import com.mario.assistant.domain.model.TextBlock;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 「找能量」页的判定规则（纯 JVM，可单测）。
 *
 * <p>真机取证（2026-11-10 / Redmi 24129PN74C / 屏 1200x2670）：
 * 好友森林页是画布渲染，「一键收」与能量气泡都不在无障碍树里，只能靠 OCR 定位。
 * 一键收收集完按钮会消失；上滑切换下一位好友，下一位又出现「一键收」；
 * 少数好友有两批能量，第一轮收完稍后还会再出一次按钮。</p>
 */
public final class EnergyPagePolicy {
    /** 单次试运行最多切换多少位好友，防止在好友链上无限上滑。 */
    public static final int MAX_FRIENDS = 1000;
    /** 连续多少位好友没有可收能量就收尾（真机 2026-11-22：100 连空扫不到画布中后段的可收好友，放宽到 600）。 */
    public static final int MAX_EMPTY_FRIENDS = 600;
    /** 自己树上/边上最多点几个能量气泡。 */
    public static final int MAX_SELF_BUBBLES = 8;
    /** 同一位好友最多点几次「一键收」（有些好友有两批能量）。 */
    public static final int MAX_COLLECT_PER_FRIEND = 2;

    private static final Pattern BUBBLE =
            Pattern.compile("^\\d+(\\.\\d+)?\\s*(g|kg|G|KG)$");

    private EnergyPagePolicy() { }

    /** 收集全部能量的入口按钮。 */
    public static boolean isCollectAll(String text) {
        if (text == null) return false;
        String normalized = text.replaceAll("[\\s\\p{Punct}，。！？、；：‘’“”]+", "");
        return normalized.equals("一键收") || normalized.equals("一键收能量");
    }

    /** 基于已记录的右侧按钮栏，最终区域仍须在不同设备上复测。 */
    public static Bounds collectButtonRoi(int width, int height) {
        return RoiGeometry.fromRatios(width, height, 0.74, 0.15, 1.0, 0.90);
    }

    public static boolean isCollectCandidate(TextBlock box, Bounds roi) {
        return box != null && roi != null && !roi.isEmpty() && box.hasBounds()
                && Float.isFinite(box.confidence) && box.confidence >= 0.7f
                && box.left >= roi.left && box.top >= roi.top
                && box.right <= roi.right && box.bottom <= roi.bottom
                && isCollectAll(box.text);
    }

    /** 道具确认弹窗必须同时识别标题和使用按钮，不能把好友页的「用道具」当作弹窗。 */
    public static boolean isDoubleClickCardDialog(List<String> texts) {
        if (texts == null) return false;
        boolean title = false;
        boolean use = false;
        for (String text : texts) {
            if (text == null) continue;
            String normalized = text.replaceAll("\\s+", "");
            if (normalized.contains("限时双击卡")) title = true;
            if (normalized.contains("立即使用")) use = true;
        }
        return title && use;
    }

    /** 好友留言面板同时显示输入提示与发送按钮。 */
    public static boolean isMessagePanel(List<String> texts) {
        if (texts == null) return false;
        boolean message = false;
        boolean send = false;
        for (String text : texts) {
            if (text == null) continue;
            String normalized = text.replaceAll("\\s+", "");
            if (normalized.equals("留言")) message = true;
            if (normalized.equals("发送")) send = true;
        }
        return message && send;
    }

    public static boolean isWateringPanel(List<String> texts) {
        if (texts == null) return false;
        boolean title = false;
        boolean send = false;
        for (String text : texts) {
            if (text == null) continue;
            String normalized = text.replaceAll("\\s+", "");
            if (normalized.contains("浇水") && normalized.contains("克数")) title = true;
            if (normalized.contains("送给TA")) send = true;
        }
        return title && send;
    }

    /** 好友森林页锚点：上划提示只在好友页出现。 */
    public static boolean isFriendPage(List<String> texts) {
        if (texts == null) return false;
        for (String text : texts) {
            if (text != null && text.contains("上划找更多能量")) return true;
        }
        return false;
    }

    /**
     * 单个好友的森林页（区别于「找能量」列表）。
     *
     * <p>真机取证（2026-11-22）：好友森林页底部同样有「上划找更多能量」，仅靠 isFriendPage
     * 会把好友页误判成列表继续上滑；上滑会经过其能量气泡与右侧道具栏，实测误触了「限时双击卡」。
     * 「用道具/送道具/浇水/留言/TA待收」是好友页独有的文案，列表页没有。</p>
     */
    public static boolean isFriendTreePage(List<String> texts) {
        if (texts == null) return false;
        for (String text : texts) {
            if (text == null) continue;
            if (text.contains("用道具") || text.contains("送道具")
                    || text.contains("浇水") || text.contains("留言")
                    || text.contains("TA待收")) return true;
        }
        return false;
    }

    /**
     * 森林主页锚点：底部有「找能量」按钮。
     *
     * <p>真机踩到：奖励页有「找能量共获得 627g」，只按 contains("找能量") 会把奖励页认成主页，
     * 随后把奖励页上的数字当能量气泡点掉。这里排除非按钮文案，并排除奖励弹窗。</p>
     */
    public static boolean isForestHome(List<String> texts) {
        if (texts == null) return false;
        if (isRewardSheet(texts)) return false;
        for (String text : texts) {
            if (text == null) continue;
            if (text.contains("森林广场")) return true;
            if (text.contains("找能量") && !text.contains("找能量共获得")) return true;
        }
        return false;
    }

    /** 能量气泡文案：严格「数字 + g」，避免把「立得5g」「36g 10天」当成气泡。 */
    public static boolean isEnergyBubble(String text) {
        return text != null && BUBBLE.matcher(text.trim()).matches();
    }

    /**
     * 气泡是否落在树冠可收区域。
     *
     * <p>真机（1200x2670）实测的干扰项：右上「252716g」总能量、右下 PK 进度「540g / 674g」、
     * 左上「0g」计数、右侧「1t」抽奖入口都在 x&gt;0.80 或 x&lt;0.12；成熟气泡集中在树冠周围。
     * 收窄到中间区域，宁可少收也不误点。</p>
     */
    public static boolean isBubbleInTreeBand(int centerX, int centerY, int width, int height) {
        if (width <= 0 || height <= 0) return false;
        double xRatio = centerX / (double) width;
        double yRatio = centerY / (double) height;
        return xRatio > 0.12 && xRatio < 0.80 && yRatio > 0.14 && yRatio < 0.60;
    }

    /**
     * 是否是「奖励」弹窗。
     *
     * <p>真机取证（2026-11-10 15:03）：点「找能量」后页面常被奖励弹窗盖住，
     * 弹窗里只有「今日继续赚能量 / 去守护 / 去下单 / 去完成」等文案，没有好友页的「上划找更多能量」。
     * 命中后必须先关掉它，否则会被误判成「已离开好友页」。</p>
     */
    public static boolean isRewardSheet(List<String> texts) {
        if (texts == null) return false;
        boolean headline = false;
        boolean action = false;
        for (String text : texts) {
            if (text == null) continue;
            // 奖励页独有文案，出现即判定
            if (text.contains("找能量共获得")) return true;
            if (text.contains("今日继续赚能量") || text.contains("任务进度")
                    || text.contains("今日累计奖励")) headline = true;
            if (text.contains("去守护") || text.contains("去下单")
                    || text.contains("去完成") || text.contains("立即领取")) action = true;
        }
        return headline && action;
    }

    /** 连续空好友数达到阈值即收尾。 */
    public static boolean shouldStop(int emptyFriends) {
        return emptyFriends >= MAX_EMPTY_FRIENDS;
    }

    /**
     * 「找能量」入口的点击落点：OCR 框中心。
     *
     * <p>真机取证（2026-11-22 / 25102RKBEC / 屏 1200x2608）：入口是橙色胶囊按钮（左侧含手势图标），
     * OCR 框「找能量 >」框住按钮中部的文字串，框中心正好落在按钮热区内。
     * 旧机型「框左移 0.28 框宽、上移 0.2 框高」的落点在本机会点进按钮左缘外的画布死区，
     * 点击后页面不跳转，runner 会陷入无限重试。</p>
     */
    public static int[] energyEntryTapPoint(int left, int top, int right, int bottom) {
        return new int[]{(left + right) / 2, (top + bottom) / 2};
    }

    /**
     * 好友森林页翻页滑动（「上划找更多能量」）的安全通道：x=0.715w，起点 0.728h，终点 0.345h。
     *
     * <p>真机取证（2026-11-22 / 1200x2608）：能量气泡带在 x 0.08~0.68、y 0.17~0.30（各页有差异）；
     * 右侧 x≥0.74w 是「一键收/用道具/浇水」按钮栏，x≥0.76w 是倒计时气泡。旧滑动终点 (0.5w, 0.25h)
     * 正落在气泡带里，被画布判定为点击气泡，误开「限时双击卡」。中缝 x=0.715w 两侧各留 ≥50px 空隙，
     * 终点 (0.345w 高度) 四周均为无交互空区，起终点都不落任何可点元素。</p>
     */
    public static int[] friendCanvasSwipe(int width, int height) {
        int x = (int) (width * 0.715);
        return new int[]{x, (int) (height * 0.728), x, (int) (height * 0.345)};
    }

    public static boolean reachedFriendBudget(int visited) {
        return visited >= MAX_FRIENDS;
    }

    /** 同一好友还能不能再点一次一键收。 */
    public static boolean canCollectAgain(int tapsOnFriend) {
        return tapsOnFriend < MAX_COLLECT_PER_FRIEND;
    }
}
