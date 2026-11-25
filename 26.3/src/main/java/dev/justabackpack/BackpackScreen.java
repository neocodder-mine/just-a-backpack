package dev.justabackpack;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;

final class BackpackScreen extends AbstractContainerScreen<BackpackMenu> {
    private static final Identifier CHEST = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final Identifier CUSTOMIZATION_BACKGROUND =
            Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "textures/gui/backpack_customization.png");
    private static final Component CUSTOMIZATION = Component.translatable("gui.justabackpack.customization");
    private static final Component MODEL = Component.translatable("gui.justabackpack.model");
    private static final int CHEST_WIDTH = 176;
    private static final int CUSTOMIZATION_WIDTH = 202;
    private static final int PREVIEW_LEFT = 9;
    private static final int PREVIEW_TOP = 31;
    private static final int LIST_LEFT = 101;
    private static final int LIST_WIDTH = 92;
    private static final int DETAILS_TOP = 71;
    private static final int MODELS_PER_PAGE = 3;

    private final BackpackPreview preview = new BackpackPreview(new ItemStack(JustABackpack.BACKPACK.get()));
    private final BackpackDescription description = new BackpackDescription();
    private List<BackpackModels.Style> styles = List.of();
    private final List<BackpackControl> modelOptions = new ArrayList<>();
    private BackpackControl previousPage;
    private BackpackControl nextPage;
    private int page;
    private BackpackControl customizationButton;
    private BackpackControl dropdown;
    private boolean customizing;
    private boolean expanded;

    BackpackScreen(BackpackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CHEST_WIDTH, 114 + menu.getRowCount() * 18);
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        if (customizing) {
            leftPos = (width - CUSTOMIZATION_WIDTH) / 2;
        }
        modelOptions.clear();
        if (!customizing) {
            int tabWidth = font.width(CUSTOMIZATION) + 28;
            if (width < CHEST_WIDTH + tabWidth + 4) {
                tabWidth = BackpackControl.TAB_ICON_WIDTH;
            }
            leftPos = Math.max(2, Math.min(leftPos, width - imageWidth - tabWidth));
            int tabX = Math.min(leftPos + imageWidth - 2, width - tabWidth);
            customizationButton = addRenderableWidget(new BackpackControl(
                    BackpackControl.Kind.TAB, tabX, topPos, tabWidth, BackpackControl.TAB_HEIGHT, CUSTOMIZATION, button -> {
                        if (menu.getCarried().isEmpty()) {
                            showTab(true);
                        }
                    }));
            customizationButton.active = menu.getCarried().isEmpty();
            return;
        }

        styles = BackpackModels.styles();
        int listX = leftPos + LIST_LEFT;
        int listY = topPos + 46;
        dropdown = addRenderableWidget(new BackpackControl(
                BackpackControl.Kind.SELECTOR, listX, listY, LIST_WIDTH, 20, Component.empty(),
                button -> setExpanded(!expanded)));

        for (int i = 0; i < MODELS_PER_PAGE; i++) {
            int row = i;
            modelOptions.add(addRenderableWidget(new BackpackControl(
                    BackpackControl.Kind.OPTION, listX, listY + 20 + row * 18, LIST_WIDTH, 18,
                    Component.empty(), button -> selectStyle(styles.get(page * MODELS_PER_PAGE + row)))));
        }

        previousPage = addRenderableWidget(new BackpackControl(
                BackpackControl.Kind.BACK, listX, listY + 76, 45, 11,
                Component.literal("<"), button -> changePage(-1)));
        previousPage.setTooltip(Tooltip.create(Component.translatable("gui.justabackpack.previous_models")));
        nextPage = addRenderableWidget(new BackpackControl(
                BackpackControl.Kind.BACK, listX + 47, listY + 76, 45, 11,
                Component.literal(">"), button -> changePage(1)));
        nextPage.setTooltip(Tooltip.create(Component.translatable("gui.justabackpack.next_models")));

        addRenderableWidget(new BackpackControl(BackpackControl.Kind.BACK, listX, topPos + imageHeight - 28,
                LIST_WIDTH, 18, Component.translatable("gui.done"), button -> showTab(false)));
        setExpanded(expanded);
    }

    private void showTab(boolean showCustomization) {
        customizing = showCustomization;
        preview.resetInteraction();
        description.update(null, Util.getMillis());
        expanded = false;
        menu.setCustomizing(showCustomization);
        setFocused(null);
        clearWidgets();
        init();
    }

    private void selectStyle(BackpackModels.Style style) {
        if (style.localUpload()) {
            BackpackModelReceiver.selectLocal(menu, style.id());
        } else {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, style.id());
        }
        setExpanded(false);
        setFocused(dropdown);
    }

    private void setExpanded(boolean expand) {
        expanded = expand;
        dropdown.setMarked(expand);
        if (expand) {
            page = Math.max(0, styles.indexOf(BackpackModels.resolve(menu.selectedStyle()))) / MODELS_PER_PAGE;
        }
        updateDropdown();
    }

    private void changePage(int delta) {
        page = Math.clamp(page + delta, 0, (styles.size() - 1) / MODELS_PER_PAGE);
        updateDropdown();
    }

    private void updateDropdown() {
        BackpackModels.Style selected = BackpackModels.resolve(menu.selectedStyle());
        setModelLabel(dropdown, selected.label());
        for (int i = 0; i < modelOptions.size(); i++) {
            int index = page * MODELS_PER_PAGE + i;
            BackpackControl option = modelOptions.get(i);
            option.visible = expanded && index < styles.size();
            if (option.visible) {
                BackpackModels.Style visible = styles.get(index);
                setModelLabel(option, visible.label());
                option.setMarked(!visible.localUpload() && visible.id() == selected.id());
            }
        }
        previousPage.visible = nextPage.visible = expanded && styles.size() > MODELS_PER_PAGE;
        previousPage.active = page > 0;
        nextPage.active = (page + 1) * MODELS_PER_PAGE < styles.size();
    }

    private void setModelLabel(BackpackControl control, Component label) {
        if (!label.equals(control.getMessage())) {
            control.setMessage(label);
            control.setTooltip(font.width(label) > LIST_WIDTH - 23 ? Tooltip.create(label) : null);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double deltaX, double deltaY) {
        if (customizing && expanded && previousPage.visible && deltaY != 0
                && x >= dropdown.getX() && x < dropdown.getX() + LIST_WIDTH
                && y >= dropdown.getY() && y < previousPage.getY() + previousPage.getHeight()) {
            changePage(deltaY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, deltaX, deltaY);
    }

    private void refreshStyles() {
        styles = BackpackModels.styles();
        page = Math.min(page, (styles.size() - 1) / MODELS_PER_PAGE);
        updateDropdown();
    }

    @Override
    protected void containerTick() {
        if (customizing) {
            refreshStyles();
        } else {
            customizationButton.active = menu.getCarried().isEmpty();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (customizing && preview.beginDrag(event.x() - leftPos - PREVIEW_LEFT, event.y() - topPos - PREVIEW_TOP, event.button())) {
            return true;
        }
        boolean handled = super.mouseClicked(event, doubleClick);
        if (getFocused() instanceof BackpackControl control && (!control.visible || !children().contains(control))) {
            setFocused(customizing ? dropdown : customizationButton);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        return (customizing && preview.drag(event.button(), deltaX, deltaY))
                || super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return (customizing && preview.endDrag(event.button(), Util.getMillis()))
                || super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (customizing && event.key() == InputConstants.KEY_ESCAPE) {
            if (expanded) {
                setExpanded(false);
                setFocused(dropdown);
            } else {
                showTab(false);
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (customizing && !expanded) {
            description.renderTooltip(graphics, font, leftPos + LIST_LEFT, topPos + DETAILS_TOP,
                    LIST_WIDTH, mouseX, mouseY, Util.getMillis());
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (customizing) {
            graphics.text(font, CUSTOMIZATION, 9, 8, 0xff404040, false);
            graphics.text(font, MODEL, LIST_LEFT + 1, 34, 0xff404040, false);
        } else {
            super.extractLabels(graphics, mouseX, mouseY);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        if (!customizing) {
            int upperHeight = menu.getRowCount() * 18 + 17;
            graphics.blit(RenderPipelines.GUI_TEXTURED, CHEST, leftPos, topPos, 0, 0, imageWidth, upperHeight, 256, 256);
            graphics.blit(RenderPipelines.GUI_TEXTURED, CHEST, leftPos, topPos + upperHeight, 0, 126, imageWidth, 96, 256, 256);
            return;
        }

        graphics.blit(RenderPipelines.GUI_TEXTURED, CUSTOMIZATION_BACKGROUND, leftPos, topPos, 0, 0,
                CUSTOMIZATION_WIDTH, imageHeight, CUSTOMIZATION_WIDTH, imageHeight);
        int id = menu.selectedStyle();
        BackpackModels.Style selected = BackpackModels.resolve(id);
        preview.render(graphics, minecraft, leftPos + PREVIEW_LEFT, topPos + PREVIEW_TOP, selected.id());

        long now = Util.getMillis();
        description.update(selected.id() == id ? selected.details() : null, now);
        if (!expanded) {
            description.render(graphics, font, leftPos + LIST_LEFT, topPos + DETAILS_TOP, LIST_WIDTH, now);
        }
    }
}
