package dev.dov.hack.echo.client.gui;

import dev.dov.hack.echo.client.EchoClient;
import dev.dov.hack.echo.client.modules.Module;
import dev.dov.hack.echo.client.modules.ModuleCategory;
import dev.dov.hack.echo.client.modules.ModuleManager;
import dev.dov.hack.echo.client.modules.internals.ClickGui;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Module menu drawn entirely with vanilla {@link DrawContext} primitives.
 *
 * <p>Echo's normal dashboard paints through its own OpenGL 4.2 renderer, which a
 * mobile launcher cannot provide (GL4ES/ANGLE expose GL ES 3.x). This screen never
 * touches that renderer: rows and tabs are plain fills plus vanilla text, so it
 * works on both desktop and Android launchers.
 */
public final class MobileDashboardScreen extends Screen {
    private static final String AUTOSAVE_PROFILE = "_autosave";
    private static final int ROW_HEIGHT = 20;
    private static final int TAB_HEIGHT = 20;
    private static final int PADDING = 4;
    private static final int HEADER_HEIGHT = 22;

    private static final int COLOR_DIM = 0xF00B0D12;
    private static final int COLOR_TAB = 0xFF23262E;
    private static final int COLOR_TAB_HOVER = 0xFF2C3039;
    private static final int COLOR_TAB_SELECTED = 0xFF3E63DD;
    private static final int COLOR_ROW = 0xFF1B1E25;
    private static final int COLOR_ROW_ENABLED = 0xFF24553A;
    private static final int COLOR_ROW_HOVER = 0xFF2A2E38;
    private static final int COLOR_TEXT = 0xFFF0F0F5;
    private static final int COLOR_MUTED = 0xFFA9AEBB;
    private static final int COLOR_ON = 0xFF6BE39A;
    private static final int COLOR_OFF = 0xFF7A8190;
    private static final int COLOR_HINT = 0xFF8C93A3;
    private static final int COLOR_SCROLLBAR = 0xFF3A3F4B;

    private ModuleCategory selectedCategory;
    private float scroll;
    private boolean dragging;
    private double dragLastY;

    /**
     * Resolved every frame: this screen is built before the client has a font,
     * so the final {@code textRenderer} field it inherits is null on Android.
     */
    private TextRenderer font;

    private int tabsPerRow;
    private int listTop;
    private int listBottom;
    private int listHeight;

    public MobileDashboardScreen() {
        super(Text.literal("Echo"));
        selectedCategory = ModuleCategory.values()[0];
    }

    @Override
    protected void init() {
        super.init();
        clippingScroll();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float tickDelta) {
        if (client == null || client.textRenderer == null) {
            return;
        }
        font = client.textRenderer;
        try {
            renderMenu(context, mouseX, mouseY);
        } catch (Throwable brokenFrame) {
            EchoClient.LOGGER.error("Echo mobile menu failed to draw a frame", brokenFrame);
            close();
        }
    }

    private void renderMenu(DrawContext context, int mouseX, int mouseY) {
        layout();
        context.fill(0, 0, width, height, COLOR_DIM);
        context.drawCenteredTextWithShadow(font, Text.literal("Echo"), width / 2, 6, COLOR_TEXT);

        renderTabs(context, mouseX, mouseY);
        renderRows(context, mouseX, mouseY);

        Text hint = Text.literal("Tap a module to toggle  ·  drag or scroll to browse  ·  ESC to close");
        context.drawCenteredTextWithShadow(font, hint, width / 2, listTop - 12, COLOR_HINT);
    }

    private void renderTabs(DrawContext context, int mouseX, int mouseY) {
        ModuleCategory[] categories = ModuleCategory.values();
        int tabWidth = tabWidth();
        for (int index = 0; index < categories.length; index++) {
            int row = index / tabsPerRow;
            int column = index % tabsPerRow;
            int x = PADDING + column * tabWidth;
            int y = HEADER_HEIGHT + row * (TAB_HEIGHT + 2);
            boolean selected = categories[index] == selectedCategory;
            boolean hovered = inside(mouseX, mouseY, x, y, x + tabWidth - 2, y + TAB_HEIGHT);
            int color = selected ? COLOR_TAB_SELECTED : (hovered ? COLOR_TAB_HOVER : COLOR_TAB);
            context.fill(x, y, x + tabWidth - 2, y + TAB_HEIGHT, color);
            context.drawCenteredTextWithShadow(
                    font,
                    Text.literal(String.valueOf(categories[index].name)),
                    x + (tabWidth - 2) / 2,
                    y + 6,
                    selected ? COLOR_TEXT : COLOR_MUTED);
        }
    }

    private void renderRows(DrawContext context, int mouseX, int mouseY) {
        List<Module> modules = modules();
        if (modules.isEmpty()) {
            context.drawCenteredTextWithShadow(
                    font,
                    Text.literal("No modules in this category"),
                    width / 2,
                    listTop + 6,
                    COLOR_MUTED);
            return;
        }
        for (int index = 0; index < modules.size(); index++) {
            int rowY = listTop + index * ROW_HEIGHT - Math.round(scroll);
            int top = Math.max(rowY, listTop);
            int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
            if (bottom <= top) {
                continue;
            }
            Module module = modules.get(index);
            boolean hovered = hoveredRow(mouseX, mouseY, rowY);
            int background = module.isEnabled() ? COLOR_ROW_ENABLED : (hovered ? COLOR_ROW_HOVER : COLOR_ROW);
            context.fill(PADDING, top, width - PADDING, bottom, background);

            String name = String.valueOf(module.getName());
            context.drawTextWithShadow(font, Text.literal(name), PADDING + 6, top + 5, COLOR_TEXT);

            String state = module.isEnabled() ? "ON" : "OFF";
            int stateWidth = font.getWidth(Text.literal(state));
            context.drawTextWithShadow(
                    font,
                    Text.literal(state),
                    width - PADDING - 6 - stateWidth,
                    top + 5,
                    module.isEnabled() ? COLOR_ON : COLOR_OFF);
        }
        renderScrollbar(context, modules.size());
    }

    private void renderScrollbar(DrawContext context, int rowCount) {
        int contentHeight = rowCount * ROW_HEIGHT;
        if (contentHeight <= listHeight) {
            return;
        }
        int barHeight = Math.max(12, listHeight * listHeight / contentHeight);
        int maxScroll = contentHeight - listHeight;
        int barTop = listTop + (int) ((listHeight - barHeight) * (scroll / maxScroll));
        context.fill(width - 3, listTop, width - 1, listBottom, COLOR_DIM);
        context.fill(width - 3, barTop, width - 1, barTop + barHeight, COLOR_SCROLLBAR);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        if (click.button() != 0) {
            return super.mouseClicked(click, doubled);
        }
        dragging = true;
        dragLastY = click.y();

        if (click.y() >= HEADER_HEIGHT && click.y() < listTop) {
            int tabWidth = tabWidth();
            int row = (int) ((click.y() - HEADER_HEIGHT) / (TAB_HEIGHT + 2));
            int column = (int) ((click.x() - PADDING) / tabWidth);
            if (row >= 0 && column >= 0 && column < tabsPerRow) {
                int index = row * tabsPerRow + column;
                ModuleCategory[] categories = ModuleCategory.values();
                if (index < categories.length) {
                    selectedCategory = categories[index];
                    scroll = 0;
                }
            }
            return true;
        }

        if (click.y() >= listTop && click.y() < listBottom) {
            int index = (int) ((click.y() - listTop + scroll) / ROW_HEIGHT);
            List<Module> modules = modules();
            if (index >= 0 && index < modules.size()) {
                modules.get(index).toggle();
                saveProfile();
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        layout();
        if (dragging) {
            scroll -= (float) (click.y() - dragLastY);
            dragLastY = click.y();
            clippingScroll();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = false;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        layout();
        scroll -= (float) vertical * ROW_HEIGHT * 2.0F;
        clippingScroll();
        return true;
    }

    @Override
    public void removed() {
        super.removed();
        saveProfile();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void layout() {
        int tabCount = ModuleCategory.values().length;
        tabsPerRow = Math.max(2, Math.min(tabCount, width / 90));
        int tabRows = (tabCount + tabsPerRow - 1) / tabsPerRow;
        listTop = HEADER_HEIGHT + tabRows * (TAB_HEIGHT + 2) + 14;
        listBottom = height - PADDING;
        listHeight = Math.max(ROW_HEIGHT, listBottom - listTop);
        clippingScroll();
    }

    private int tabWidth() {
        return Math.max(48, (width - PADDING * 2) / tabsPerRow);
    }

    private void clippingScroll() {
        List<Module> modules = modules();
        int maxScroll = Math.max(0, modules.size() * ROW_HEIGHT - listHeight);
        if (scroll < 0) {
            scroll = 0;
        } else if (scroll > maxScroll) {
            scroll = maxScroll;
        }
    }

    private List<Module> modules() {
        List<Module> result = new ArrayList<>();
        ModuleManager manager = EchoClient.ModuleManager;
        if (manager == null) {
            return result;
        }
        for (Module module : manager.featuresInCategory(selectedCategory)) {
            addShown(result, module);
        }
        if (result.isEmpty()) {
            for (Module module : ModuleManager.allFeatures()) {
                if (module != null && module.getCategory() == selectedCategory) {
                    addShown(result, module);
                }
            }
        }
        result.sort(Comparator.comparing(
                module -> String.valueOf(module.getName()), String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static void addShown(List<Module> target, Module module) {
        if (module != null && module.isVisible() && !(module instanceof ClickGui) && !target.contains(module)) {
            target.add(module);
        }
    }

    private boolean hoveredRow(int mouseX, int mouseY, int rowY) {
        return mouseX >= PADDING
                && mouseX < width - PADDING
                && mouseY >= Math.max(rowY, listTop)
                && mouseY < Math.min(rowY + ROW_HEIGHT - 2, listBottom);
    }

    private static boolean inside(int mouseX, int mouseY, int left, int top, int right, int bottom) {
        return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
    }

    private static void saveProfile() {
        if (EchoClient.ModuleConfig != null) {
            EchoClient.ModuleConfig.saveAsync(AUTOSAVE_PROFILE);
        }
    }
}
