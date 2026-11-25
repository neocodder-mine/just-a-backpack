package dev.justabackpack;

import net.minecraft.util.Util;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

final class BackpackControl extends Button {
    enum Kind { TAB, SELECTOR, OPTION, BACK }

    static final int TAB_ICON_WIDTH = 24;
    static final int TAB_HEIGHT = 22;

    private static final Identifier TAB_TEXTURE =
            Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "textures/gui/customization_tab.png");
    private static final int TAB_STRETCH_X = 21;
    private static final float TAB_ANIMATION_MS = 180.0F;

    private static final int OUTLINE = 0xff373737;
    private static final int LIGHT_EDGE = 0xffeeeeee;
    private static final int DARK_EDGE = 0xff6b6b6b;
    private static final int TEXT = 0xff383838;

    private final Kind kind;
    private boolean marked;
    private final int expandedWidth;
    private long lastTabFrame;
    private float tabProgress;

    BackpackControl(Kind kind, int x, int y, int width, int height, Component text, OnPress onPress) {
        super(x, y, kind == Kind.TAB ? TAB_ICON_WIDTH : width, height, text, onPress, DEFAULT_NARRATION);
        this.kind = kind;
        expandedWidth = width;
        if (kind == Kind.TAB && width == TAB_ICON_WIDTH) {
            setTooltip(Tooltip.create(text));
        }
    }

    void setMarked(boolean marked) {
        this.marked = marked;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (kind == Kind.TAB) {
            animateTab(Util.getMillis());
        }
        int x = getX();
        int y = getY();
        int right = x + getWidth();
        int bottom = y + getHeight();
        int mid = y + getHeight() / 2;
        boolean highlighted = active && isHoveredOrFocused();
        int surface = highlighted ? 0xffdddddd : 0xffc6c6c6;
        int ink = active ? TEXT : 0xff717171;
        var font = Minecraft.getInstance().font;

        if (kind == Kind.OPTION) {
            graphics.fill(x, y, right, bottom, OUTLINE);
            int row = highlighted ? 0xffdedede : marked ? 0xffb5b5b5 : 0xffc6c6c6;
            graphics.fill(x + 1, y, right - 1, bottom - 1, row);
            renderListLabel(graphics, font, x + 6, right - 17, mid - 4, ink);
            if (marked) {
                graphics.fill(right - 13, mid, right - 11, mid + 2, ink);
                graphics.fill(right - 11, mid + 1, right - 10, mid + 4, ink);
                graphics.fill(right - 10, mid, right - 9, mid + 3, ink);
                graphics.fill(right - 9, mid - 2, right - 8, mid + 1, ink);
            }
            return;
        }

        if (kind == Kind.TAB) {
            renderTab(graphics, highlighted);
            int labelX = x + 22;
            int labelRight = right - 5;
            if (labelRight > labelX) {
                graphics.enableScissor(labelX, y, labelRight, bottom);
                graphics.text(font, getMessage(), labelX, mid - 4, ink, false);
                graphics.disableScissor();
            }
            return;
        }

        frame(graphics, x, y, right, bottom, surface, LIGHT_EDGE, highlighted ? OUTLINE : DARK_EDGE);
        if (kind == Kind.SELECTOR) {
            int divider = right - 17;
            graphics.verticalLine(divider, y + 2, bottom - 3, DARK_EDGE);
            graphics.verticalLine(divider + 1, y + 2, bottom - 3, LIGHT_EDGE);
            renderListLabel(graphics, font, x + 6, right - 17, mid - 4, ink);
            int direction = marked ? -1 : 1;
            int base = mid - direction;
            graphics.horizontalLine(right - 13, right - 7, base, ink);
            graphics.horizontalLine(right - 12, right - 8, base + direction, ink);
            graphics.horizontalLine(right - 11, right - 9, base + direction * 2, ink);
            graphics.horizontalLine(right - 10, right - 10, base + direction * 3, ink);
        } else {
            graphics.text(font, getMessage(), x + (getWidth() - font.width(getMessage())) / 2,
                    mid - 4, ink, false);
        }
    }

    private void renderListLabel(GuiGraphicsExtractor graphics, Font font, int x, int right, int y, int color) {
        String text = getMessage().getString();
        int available = right - x;
        if (font.width(text) > available) {
            text = font.plainSubstrByWidth(text, available - font.width("…")) + "…";
        }
        graphics.text(font, text, x, y, color, false);
    }

    private void animateTab(long now) {
        long elapsed = lastTabFrame == 0L ? 0L : now - lastTabFrame;
        lastTabFrame = now;
        float step = Math.min(elapsed, 50L) / TAB_ANIMATION_MS;
        boolean expanded = active && isHoveredOrFocused();
        tabProgress = Mth.clamp(tabProgress + (expanded ? step : -step), 0.0F, 1.0F);
        float eased = tabProgress * tabProgress * (3.0F - 2.0F * tabProgress);
        setWidth(Math.round(Mth.lerp(eased, TAB_ICON_WIDTH, expandedWidth)));
    }

    private void renderTab(GuiGraphicsExtractor graphics, boolean highlighted) {
        int x = getX();
        int y = getY();
        int v = highlighted ? TAB_HEIGHT : 0;
        int atlasHeight = TAB_HEIGHT * 2;
        if (getWidth() == TAB_ICON_WIDTH) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TAB_TEXTURE, x, y, 0, v, TAB_ICON_WIDTH, TAB_HEIGHT, TAB_ICON_WIDTH, atlasHeight);
            return;
        }

        // Stretch the single column between the icon and the right edge.
        int extraWidth = getWidth() - TAB_ICON_WIDTH;
        int capWidth = TAB_ICON_WIDTH - TAB_STRETCH_X;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TAB_TEXTURE, x, y, 0, v, TAB_STRETCH_X, TAB_HEIGHT, TAB_ICON_WIDTH, atlasHeight);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TAB_TEXTURE, x + TAB_STRETCH_X, y, TAB_STRETCH_X, v,
                extraWidth, TAB_HEIGHT, 1, TAB_HEIGHT, TAB_ICON_WIDTH, atlasHeight);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TAB_TEXTURE, x + TAB_STRETCH_X + extraWidth, y,
                TAB_STRETCH_X, v, capWidth, TAB_HEIGHT, TAB_ICON_WIDTH, atlasHeight);
    }

    static void frame(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int surface, int top, int base) {
        graphics.fill(x + 1, y, right - 1, bottom, OUTLINE);
        graphics.fill(x, y + 1, right, bottom - 1, OUTLINE);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, surface);
        graphics.horizontalLine(x + 2, right - 3, y + 1, top);
        graphics.verticalLine(x + 1, y + 2, bottom - 3, top);
        graphics.horizontalLine(x + 2, right - 2, bottom - 2, base);
        graphics.verticalLine(right - 2, y + 2, bottom - 2, base);
    }
}
