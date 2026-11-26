package dev.justabackpack;

import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class BackpackDescription {
    private static final Component AUTHOR = Component.translatable("gui.justabackpack.idea_author");
    private static final int HEIGHT = 60;
    private static final int MAX_LINES = 3;
    private static final long SLIDE_MILLIS = 380L;
    private BackpackModels.Details details;
    private long startedAt;

    void update(BackpackModels.Details visible, long now) {
        if (!Objects.equals(details, visible)) {
            details = visible;
            startedAt = now;
        }
    }

    int slideOffset(int width, long now) {
        float progress = Mth.clamp((now - startedAt) / (float) SLIDE_MILLIS, 0.0F, 1.0F);
        float remaining = 1.0F - progress;
        return Math.round(width * remaining * remaining * remaining);
    }

    void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, long now) {
        if (details == null) {
            return;
        }

        int left = x + slideOffset(width, now);
        if (left == x + width) {
            return;
        }
        graphics.enableScissor(x, y, x + width, y + HEIGHT);
        try {
            BackpackControl.frame(graphics, left, y, left + width, y + HEIGHT,
                    0xffbababa, 0xffe8e8e8, 0xff858585);
            graphics.text(font, AUTHOR, left + 5, y + 5, 0xff505050, false);
            graphics.text(font, details.author(), left + 5, y + 16, 0xff292929, false);
            graphics.horizontalLine(left + 5, left + width - 6, y + 27, 0xff929292);

            var lines = font.split(details.description(), width - 10);
            for (int i = 0; i < Math.min(MAX_LINES, lines.size()); i++) {
                graphics.text(font, lines.get(i), left + 5, y + 32 + i * 9, 0xff404040, false);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    void renderTooltip(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY, long now) {
        if (details != null && slideOffset(width, now) == 0
                && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + HEIGHT
                && font.split(details.description(), width - 10).size() > MAX_LINES) {
            graphics.setComponentTooltipForNextFrame(font, List.of(details.description()), mouseX, mouseY);
        }
    }
}
