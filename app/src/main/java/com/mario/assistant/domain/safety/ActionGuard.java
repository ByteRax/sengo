package com.mario.assistant.domain.safety;

import com.mario.assistant.domain.forest.EnergyPagePolicy;
/**
 * 所有点击文案的统一安全闸门。
 * 硬边界：绝不下单/支付/购买/充值/开通/借款/投保，绝不下载或安装应用；
 * 「找能量」页只允许「一键收」。
 */
public final class ActionGuard {
    public enum Surface { ENERGY_PAGE, NAVIGATION }

    public static final class Decision {
        public final boolean allowed;
        public final String reason;

        private Decision(boolean allowed, String reason) {
            this.allowed = allowed;
            this.reason = reason;
        }

        static Decision allow(String reason) { return new Decision(true, reason); }
        static Decision deny(String reason) { return new Decision(false, reason); }
    }

    private static final String[] FORBIDDEN = {
            "下载", "安装", "下单", "购买", "支付", "充值", "开通", "续费", "订购",
            "借款", "贷款", "投保", "保险", "签约"
    };
    private ActionGuard() { }

    public static Decision evaluate(Surface surface, String label) {
        String text = label == null ? "" : label.replace(" ", "").trim();
        if (text.isEmpty()) return Decision.deny("文案为空");
        if (surface == Surface.ENERGY_PAGE) {
            return EnergyPagePolicy.isCollectAll(text) ? Decision.allow("一键收")
                    : Decision.deny("找能量页只允许「一键收」");
        }
        for (String forbidden : FORBIDDEN) {
            if (text.contains(forbidden)) return Decision.deny("禁止交易/安装类文案：" + forbidden);
        }
        return Decision.allow("页面导航");
    }
}
