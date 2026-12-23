package com.cleanroommc.modularui.widgets;

import com.cleanroommc.modularui.utils.SIPrefix;
import com.cleanroommc.modularui.widgets.slot.FluidSlot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AbstractFluidDisplayWidgetTest {

    @Test
    void builtInWidgetsUseTheSharedAmountText() {
        assertFalse(AbstractFluidDisplayWidget.overridesUnit(FluidSlot.class));
        assertFalse(AbstractFluidDisplayWidget.overridesUnit(FluidDisplayWidget.class));
        assertFalse(AbstractFluidDisplayWidget.overridesUnit(Plain.class));
    }

    @Test
    void subclassesThatPickTheirOwnUnitKeepIt() {
        assertTrue(AbstractFluidDisplayWidget.overridesUnit(CustomUnit.class));
        assertTrue(AbstractFluidDisplayWidget.overridesUnit(CustomPrefix.class));
        assertTrue(AbstractFluidDisplayWidget.overridesUnit(CustomAmount.class));
        assertTrue(AbstractFluidDisplayWidget.overridesUnit(ExtendsCustomUnit.class));
    }

    abstract static class Plain extends AbstractFluidDisplayWidget<Plain> {}

    abstract static class CustomUnit extends AbstractFluidDisplayWidget<CustomUnit> {

        @Override
        public String getBaseUnit() {
            return "mB";
        }
    }

    abstract static class ExtendsCustomUnit extends CustomUnit {}

    abstract static class CustomPrefix extends AbstractFluidDisplayWidget<CustomPrefix> {

        @Override
        public SIPrefix getBaseUnitSiPrefix() {
            return SIPrefix.Kilo;
        }
    }

    abstract static class CustomAmount extends AbstractFluidDisplayWidget<CustomAmount> {

        @Override
        public double getBaseUnitAmount(double amount) {
            return amount / 144;
        }
    }
}
