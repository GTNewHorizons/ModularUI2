package com.cleanroommc.modularui.widgets;

import com.cleanroommc.modularui.ModularUI;
import com.cleanroommc.modularui.api.ITheme;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.integration.recipeviewer.RecipeViewerIngredientProvider;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.MathUtils;
import com.cleanroommc.modularui.utils.NumberFormat;
import com.cleanroommc.modularui.utils.SIPrefix;
import com.cleanroommc.modularui.utils.fluid.FluidUtils;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widget.sizer.Box;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatConfig;
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil;
import gregtech.api.util.GTUtility;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

public abstract class AbstractFluidDisplayWidget<W extends AbstractFluidDisplayWidget<W>> extends Widget<W> implements RecipeViewerIngredientProvider {

    public static final String UNIT_BUCKET = "B";
    public static final String UNIT_LITER = "L";

    // Widget classes that override how the unit is picked, so they keep their own amount text
    private static final ClassValue<Boolean> CUSTOM_UNIT_CLASSES = new ClassValue<Boolean>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            return overridesUnit(type);
        }
    };

    private final Box contentPadding = new Box().all(1);
    private @Nullable String unit = null;
    private @Nullable SIPrefix baseUnitPrefix = null;
    private boolean flipLighterThanAir = true;

    protected AbstractFluidDisplayWidget() {
        size(18);
    }

    @Override
    protected WidgetThemeEntry<?> getWidgetThemeInternal(ITheme theme) {
        return theme.getFluidSlotTheme();
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        FluidStack fluid = getFluidStack();
        if (fluid == null || FluidUtils.fluidAmount(fluid) <= 0) return;
        int x = this.contentPadding.getLeft();
        int y = this.contentPadding.getTop();
        int w = getArea().width - this.contentPadding.horizontal();
        int h = getArea().height - this.contentPadding.vertical();
        double c = getCapacityLong();
        if (c > 0) {
            int newH = (int) MathUtils.rescaleLinear(FluidUtils.fluidAmount(fluid), 0, c, 1, h);
            // 1.12 has a method called isLighterThanAir(), using isGaseous() as a replacement here
            if (!this.flipLighterThanAir || !fluid.getFluid().isGaseous()) y += h - newH;
            h = newH;
        }
        GuiDraw.drawFluidTexture(fluid, x, y, w, h, context.getCurrentDrawingZ());
    }

    @Override
    public void drawOverlay(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        super.drawOverlay(context, widgetTheme);
        FluidStack fluid = getFluidStack();
        if (fluid != null && displayAmountText()) {
            if (this.unit != null || this.baseUnitPrefix != null || CUSTOM_UNIT_CLASSES.get(getClass())) {
                String s = NumberFormat.format(getBaseUnitAmount(FluidUtils.fluidAmount(fluid)), NumberFormat.AMOUNT_TEXT) + getBaseUnit();
                // it doesn't consider the 1px border in item slots for amount text, but it looks weird when it touches the left border, so
                // we only apply padding there
                GuiDraw.drawScaledAlignedTextInBox(s, this.contentPadding.getLeft(), 0, getArea().width - this.contentPadding.getLeft(), getArea().height, Alignment.BottomRight);
            } else {
                drawSlotAmount(NumberFormatUtil.formatFluidSlotAmount(FluidUtils.fluidAmount(fluid)), this.contentPadding.getLeft(), this.contentPadding.getTop(),
                        getArea().width - this.contentPadding.horizontal(), getArea().height - this.contentPadding.vertical());
            }
        }
    }

    static boolean overridesUnit(Class<?> type) {
        return isOverridden(type, "getBaseUnit") || isOverridden(type, "getBaseUnitSiPrefix")
                || isOverridden(type, "getBaseUnitAmount", double.class);
    }

    private static boolean isOverridden(Class<?> type, String name, Class<?>... parameterTypes) {
        try {
            return type.getMethod(name, parameterTypes).getDeclaringClass() != AbstractFluidDisplayWidget.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static void drawSlotAmount(String text, int x, int y, int width, int height) {
        FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
        int textWidth = fontRenderer.getStringWidth(text);
        float scale = fontRenderer.getUnicodeFlag() ? 0.75f : 0.5f;
        if (textWidth * scale > width) scale = (float) width / textWidth;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y + height, 0);
        GL11.glScalef(scale, scale, 1);
        // The last row of the font is padding, so the text sits on the bottom edge
        fontRenderer.drawString(text, 0, 1 - fontRenderer.FONT_HEIGHT, 0xFFFFFF, true);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    protected abstract boolean displayAmountText();

    @Nullable
    protected abstract FluidStack getFluidStack();

    @Override
    public @Nullable ItemStack getStackForRecipeViewer() {
        if (ModularUI.Mods.GT5U.isLoaded()) {
            return GTUtility.getFluidDisplayStack(getFluidStack(), false);
        }
        return null;
    }

    /**
     * Return a positive value if the fluid should be drawn partly depending on the amount filled.
     *
     * @return capacity in milli buckets or zero/negative if fluid should always be drawn full
     */
    protected int getCapacity() {
        return 0;
    }

    /**
     * Return a positive value if the fluid should be drawn partly depending on the amount filled.
     *
     * @return capacity in milli buckets or zero/negative if fluid should always be drawn full
     */
    protected long getCapacityLong() { return getCapacity(); }

    public double getBaseUnitAmount(double amount) {
        return amount * getBaseUnitSiPrefix().factor;
    }

    public final String getUnit() {
        return getBaseUnitSiPrefix().stringSymbol + getBaseUnit();
    }

    /**
     * @return the explicitly set base unit, or the one matching the fluid unit configured in GTNHLib
     */
    public String getBaseUnit() {
        if (this.unit != null) return this.unit;
        return usesMilliBuckets() ? UNIT_BUCKET : UNIT_LITER;
    }

    public SIPrefix getBaseUnitSiPrefix() {
        if (this.baseUnitPrefix != null) return this.baseUnitPrefix;
        return usesMilliBuckets() ? SIPrefix.Milli : SIPrefix.One;
    }

    private boolean usesMilliBuckets() {
        return NumberFormatConfig.useForgeFluidMillibuckets;
    }

    public boolean isFlipLighterThanAir() {
        return flipLighterThanAir;
    }

    public W contentPadding(int left, int right, int top, int bottom) {
        this.contentPadding.all(left, right, top, bottom);
        return getThis();
    }

    public W contentPadding(int horizontal, int vertical) {
        this.contentPadding.all(horizontal, vertical);
        return getThis();
    }

    public W contentPadding(int all) {
        this.contentPadding.all(all);
        return getThis();
    }

    public W contentPaddingLeft(int val) {
        this.contentPadding.left(val);
        return getThis();
    }

    public W contentPaddingRight(int val) {
        this.contentPadding.right(val);
        return getThis();
    }

    public W contentPaddingTop(int val) {
        this.contentPadding.top(val);
        return getThis();
    }

    public W contentPaddingBottom(int val) {
        this.contentPadding.bottom(val);
        return getThis();
    }

    public W fluidUnit(String baseUnitSymbol, SIPrefix baseUnitPrefix) {
        this.unit = baseUnitSymbol;
        this.baseUnitPrefix = baseUnitPrefix;
        return getThis();
    }

    /**
     * Determines if a partially filled fluid should be drawn from the top instead of the bottom if the current fluid is lighter than air.
     * When the full fluid is drawn (when {@link #getCapacity()} returns 0) this does nothing.
     */
    public W flipLighterThanAir(boolean flipLighterThanAir) {
        this.flipLighterThanAir = flipLighterThanAir;
        return getThis();
    }

    public Box getContentPadding() {
        return contentPadding;
    }

    public SIPrefix getBaseUnitPrefix() {
        return baseUnitPrefix;
    }
}
