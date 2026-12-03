package com.mario.assistant;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.mario.assistant.domain.safety.ActionGuard;

import org.junit.Test;

public class ActionGuardTest {
    @Test public void energyPageOnlyAllowsCollectAll() {
        assertTrue(ActionGuard.evaluate(ActionGuard.Surface.ENERGY_PAGE, "一键收").allowed);
        assertTrue(ActionGuard.evaluate(ActionGuard.Surface.ENERGY_PAGE, "一 键，收！").allowed);
        assertFalse(ActionGuard.evaluate(ActionGuard.Surface.ENERGY_PAGE, "一键收去下单").allowed);
        assertFalse(ActionGuard.evaluate(ActionGuard.Surface.ENERGY_PAGE, "一键浇水").allowed);
        assertFalse(ActionGuard.evaluate(ActionGuard.Surface.ENERGY_PAGE, "送道具").allowed);
        assertFalse(ActionGuard.evaluate(ActionGuard.Surface.ENERGY_PAGE, "留言").allowed);
    }

    @Test public void navigationRejectsTradeAndAcceptsEntry() {
        assertTrue(ActionGuard.evaluate(ActionGuard.Surface.NAVIGATION, "蚂蚁森林").allowed);
        assertFalse(ActionGuard.evaluate(ActionGuard.Surface.NAVIGATION, "开通会员").allowed);
    }

}
