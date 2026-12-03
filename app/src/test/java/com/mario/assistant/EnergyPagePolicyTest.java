package com.mario.assistant;

import com.mario.assistant.domain.forest.EnergyPagePolicy;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

/** 收能量页规则：一键收识别、气泡边界、好友循环收敛。 */
public class EnergyPagePolicyTest {
    private static final int W = 1200;
    private static final int H = 2670;

    @Test public void recognizesCollectAllButton() {
        assertTrue(EnergyPagePolicy.isCollectAll("一键收"));
        assertTrue(EnergyPagePolicy.isCollectAll("一键收能量"));
        assertTrue(EnergyPagePolicy.isCollectAll(" 一键收 "));
        assertFalse(EnergyPagePolicy.isCollectAll("用道具"));
        assertFalse(EnergyPagePolicy.isCollectAll("一键收 用道具"));
        assertFalse(EnergyPagePolicy.isCollectAll(null));
        assertTrue(EnergyPagePolicy.isCollectAll("一 键，收！"));
        assertFalse(EnergyPagePolicy.isCollectAll("一键收，去下单"));
    }

    @Test public void collectCandidatesRequireConfidenceAndEntireBoxWithinRoi() {
        Bounds roi = EnergyPagePolicy.collectButtonRoi(1200, 2608);
        assertTrue(EnergyPagePolicy.isCollectCandidate(
                new TextBlock("一键收", 930, 1500, 1100, 1560, 0.9f), roi));
        assertFalse(EnergyPagePolicy.isCollectCandidate(
                new TextBlock("一键收", 930, 1500, 1100, 1560, 0.69f), roi));
        assertFalse(EnergyPagePolicy.isCollectCandidate(
                new TextBlock("一键收", 880, 1500, 1100, 1560, 0.9f), roi));
        assertFalse(EnergyPagePolicy.isCollectCandidate(
                new TextBlock("一键收", 930, 1500, 1100, 1560, Float.NaN), roi));
        assertFalse(EnergyPagePolicy.isCollectCandidate(
                new TextBlock("一键收去下单", 930, 1500, 1100, 1560, 0.9f), roi));
    }

    @Test public void cardDialogRequiresTitleAndUseAction() {
        assertTrue(EnergyPagePolicy.isDoubleClickCardDialog(Arrays.asList("限时双击卡", "立即使用", "用道具")));
        assertFalse(EnergyPagePolicy.isDoubleClickCardDialog(Arrays.asList("用道具", "立即使用")));
        assertFalse(EnergyPagePolicy.isDoubleClickCardDialog(Collections.singletonList("限时双击卡")));
        assertFalse(EnergyPagePolicy.isDoubleClickCardDialog(null));
    }

    @Test public void messagePanelRequiresInputAndSend() {
        assertTrue(EnergyPagePolicy.isMessagePanel(Arrays.asList("留言", "发送")));
        assertFalse(EnergyPagePolicy.isMessagePanel(Arrays.asList("留言", "一键收")));
        assertFalse(EnergyPagePolicy.isMessagePanel(Collections.singletonList("发送")));
    }

    @Test public void wateringPanelRequiresTitleAndSendAction() {
        assertTrue(EnergyPagePolicy.isWateringPanel(Arrays.asList("请选择为TA浇水的克数", "送给 TA")));
        assertFalse(EnergyPagePolicy.isWateringPanel(Arrays.asList("浇水", "送给TA")));
        assertFalse(EnergyPagePolicy.isWateringPanel(Collections.singletonList("请选择为TA浇水的克数")));
    }

    @Test public void bubbleMustBePlainNumberInGrams() {
        assertTrue(EnergyPagePolicy.isEnergyBubble("25g"));
        assertTrue(EnergyPagePolicy.isEnergyBubble("5g"));
        assertTrue(EnergyPagePolicy.isEnergyBubble("1.5kg"));
        // 真机上「立得5g」「36g 10天」是标签不是气泡，点它们会跑到别的页面
        assertFalse(EnergyPagePolicy.isEnergyBubble("立得5g"));
        assertFalse(EnergyPagePolicy.isEnergyBubble("36g 10天"));
        assertFalse(EnergyPagePolicy.isEnergyBubble("绿色能量"));
    }

    @Test public void bubbleBandExcludesHeaderAndPlazaCards() {
        // 真机坐标：树冠附近的成熟气泡（1200x2670 下 y≈600~900）
        assertTrue(EnergyPagePolicy.isBubbleInTreeBand(480, 700, W, H));
        // 右上角总能量 252716g
        assertFalse(EnergyPagePolicy.isBubbleInTreeBand(1040, 300, W, H));
        // 右下 PK 进度 540g（真机 2026-11-10 误点后跳到了 PK 页）
        assertFalse(EnergyPagePolicy.isBubbleInTreeBand(1060, 1080, W, H));
        // 左上角「0g」绿色能量计数
        assertFalse(EnergyPagePolicy.isBubbleInTreeBand(30, 1250, W, H));
        // 底部森林广场卡片 260g
        assertFalse(EnergyPagePolicy.isBubbleInTreeBand(360, 2440, W, H));
    }

    @Test public void friendPageAnchorIsScrollHint() {
        assertTrue(EnergyPagePolicy.isFriendPage(Collections.singletonList("上划找更多能量")));
        assertFalse(EnergyPagePolicy.isFriendPage(Arrays.asList("找能量", "森林广场")));
        assertFalse(EnergyPagePolicy.isFriendPage(null));
    }

    @Test public void forestHomeAnchorDiffersFromFriendPage() {
        assertTrue(EnergyPagePolicy.isForestHome(Collections.singletonList("找能量")));
        assertFalse(EnergyPagePolicy.isForestHome(Collections.singletonList("上划找更多能量")));
    }

    @Test public void stopsAfterEmptyFriendStreak() {
        assertFalse(EnergyPagePolicy.shouldStop(EnergyPagePolicy.MAX_EMPTY_FRIENDS - 1));
        assertTrue(EnergyPagePolicy.shouldStop(EnergyPagePolicy.MAX_EMPTY_FRIENDS));
    }

    @Test public void energyEntryTapsBoxCenter() {
        // 真机 2026-11-22：OCR 框 (924,1687)-(1183,1757)，框中心即按钮热区中心；
        // 旧「左移 0.28 框宽」落点 (852,1673) 在按钮左缘 (≈888) 之外，点击无效。
        int[] p = EnergyPagePolicy.energyEntryTapPoint(924, 1687, 1183, 1757);
        assertEquals(1053, p[0]);
        assertEquals(1722, p[1]);
    }

    @Test public void friendTreePageIsNotTheList() {
        // 真机 2026-11-22：好友森林页 footer 也有「上划找更多能量」，仅靠它会误判成列表；
        // 道具栏/待收文案是好友页独有。
        assertTrue(EnergyPagePolicy.isFriendTreePage(Arrays.asList("用道具", "浇水")));
        assertTrue(EnergyPagePolicy.isFriendTreePage(Collections.singletonList("TA待收的能量 20g")));
        assertFalse(EnergyPagePolicy.isFriendTreePage(Arrays.asList("一键收", "上划找更多能量")));
        assertFalse(EnergyPagePolicy.isFriendTreePage(Collections.singletonList("森林广场")));
    }

    @Test public void friendCanvasSwipeStaysInSafeCorridor() {
        // 真机 2026-11-22（1200x2608）：中缝 x=858 避开气泡带（最右气泡 x≈690/810）与
        // 一键收/道具栏（x≥888）、倒计时气泡（x≥910）；终点 y=899 落在气泡带（y≤790）下方的空区。
        int[] s = EnergyPagePolicy.friendCanvasSwipe(1200, 2608);
        assertEquals(858, s[0]);
        assertEquals(1898, s[1]);
        assertEquals(858, s[2]);
        assertEquals(899, s[3]);
    }

    @Test public void friendBudgetCapsRunawaySwiping() {
        assertFalse(EnergyPagePolicy.reachedFriendBudget(EnergyPagePolicy.MAX_FRIENDS - 1));
        assertTrue(EnergyPagePolicy.reachedFriendBudget(EnergyPagePolicy.MAX_FRIENDS));
    }

    @Test public void sameFriendMayBeCollectedTwiceOnly() {
        assertTrue(EnergyPagePolicy.canCollectAgain(0));
        assertTrue(EnergyPagePolicy.canCollectAgain(1));
        assertFalse(EnergyPagePolicy.canCollectAgain(2));
        assertEquals(2, EnergyPagePolicy.MAX_COLLECT_PER_FRIEND);
    }

    /** 真机 2026-11-10 15:07：奖励页顶着「找能量共获得 627g」，被当成主页后点了 627g。 */
    @Test public void rewardSheetIsNotMistakenForForestHome() {
        java.util.List<String> reward = Arrays.asList(
                "找能量共获得", "627g", "今日共获得1163g", "任务进度: 12/12", "立即领取");
        assertTrue(EnergyPagePolicy.isRewardSheet(reward));
        assertFalse(EnergyPagePolicy.isForestHome(reward));
        assertTrue(EnergyPagePolicy.isForestHome(Arrays.asList("找能量", "森林广场")));
    }

    /** 真机 2026-11-10 15:03：点「找能量」后被奖励弹窗盖住，被误判成离开好友页。 */
    @Test public void rewardSheetIsDetectedBeforeGivingUp() {
        assertTrue(EnergyPagePolicy.isRewardSheet(Arrays.asList(
                "奖励", "今日继续赚能量 获胜得奖励", "去守护", "去下单", "去完成")));
        assertFalse(EnergyPagePolicy.isRewardSheet(Arrays.asList(
                "上划找更多能量", "一键收")));
        assertFalse(EnergyPagePolicy.isRewardSheet(Collections.singletonList("奖励")));
        assertFalse(EnergyPagePolicy.isRewardSheet(null));
    }
}
