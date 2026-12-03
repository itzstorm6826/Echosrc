package dev.dov.hack.echo.client.gui;

import dev.dov.hack.echo.client.EchoClient;
import dev.dov.hack.echo.client.keyboard.InputKey;
import dev.dov.hack.echo.client.modules.Module;
import dev.dov.hack.echo.client.modules.ModuleCategory;
import dev.dov.hack.echo.client.modules.ModuleManager;
import dev.dov.hack.echo.client.modules.internals.ClickGui;
import dev.dov.hack.echo.client.settings.BooleanSetting;
import dev.dov.hack.echo.client.settings.ChoiceSetting;
import dev.dov.hack.echo.client.settings.ColorSetting;
import dev.dov.hack.echo.client.settings.FloatSetting;
import dev.dov.hack.echo.client.settings.IntSetting;
import dev.dov.hack.echo.client.settings.KeybindSetting;
import dev.dov.hack.echo.client.settings.Setting;
import dev.dov.hack.echo.client.settings.TextSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Module menu drawn entirely with vanilla {@link DrawContext} primitives.
 *
 * <p>Echo's normal dashboard paints through its own OpenGL 4.2 renderer, which a
 * mobile launcher cannot provide (GL4ES/ANGLE expose GL ES 3.x). This screen never
 * touches that renderer: rows and tabs are plain fills plus vanilla text, so it
 * works on both desktop and Android launchers.
 *
 * <p>It also has a settings view: tapping the arrow at the end of a module row
 * opens that module's settings, where toggles, sliders, dropdowns and keybinds can
 * be edited with a tap.
 */
public final class MobileDashboardScreen extends Screen {
    private static final String AUTOSAVE_PROFILE = "_autosave";
    private static final int ROW_HEIGHT = 20;
    private static final int TAB_HEIGHT = 20;
    private static final int PADDING = 4;
    private static final int HEADER_HEIGHT = 22;
    private static final int ARROW_WIDTH = 22;
    private static final int STEP_BUTTON = 20;
    private static final int BACK_WIDTH = 58;
    private static final int TOGGLE_WIDTH = 58;

    private static final int COLOR_DIM = 0xF00B0D12;
    private static final int COLOR_TAB = 0xFF23262E;
    private static final int COLOR_TAB_HOVER = 0xFF2C3039;
    private static final int COLOR_TAB_SELECTED = 0xFF3E63DD;
    private static final int COLOR_ROW = 0xFF1B1E25;
    private static final int COLOR_ROW_ENABLED = 0xFF24553A;
    private static final int COLOR_ROW_HOVER = 0xFF2A2E38;
    private static final int COLOR_BUTTON = 0xFF2C3039;
    private static final int COLOR_BUTTON_HOVER = 0xFF3A3F4B;
    private static final int COLOR_BUTTON_ON = 0xFF2F7D4F;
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

    /** Null while browsing the module list, set while editing one module. */
    private Module selectedModule;

    /** Keybind row that is waiting for the next pressed key, if any. */
    private Object listeningKeybind;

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
            if (selectedModule == null) {
                renderMenu(context, mouseX, mouseY);
            } else {
                renderSettings(context, mouseX, mouseY);
            }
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

        Text hint = Text.literal("Tap to toggle  ·  tap › for settings  ·  ESC closes");
        context.drawCenteredTextWithShadow(font, hint, width / 2, listTop - 12, COLOR_HINT);
    }

    private void renderSettings(DrawContext context, int mouseX, int mouseY) {
        layout();
        context.fill(0, 0, width, height, COLOR_DIM);

        boolean backHovered = inside(mouseX, mouseY, PADDING, 2, PADDING + BACK_WIDTH, HEADER_HEIGHT - 2);
        context.fill(PADDING, 2, PADDING + BACK_WIDTH, HEADER_HEIGHT - 2, backHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.drawTextWithShadow(font, Text.literal("< Back"), PADDING + 8, 7, COLOR_TEXT);

        String title = String.valueOf(selectedModule.getName());
        int toggleLeft = width - PADDING - TOGGLE_WIDTH;
        int titleSpace = Math.max(40, toggleLeft - (PADDING + BACK_WIDTH) - 16);
        if (font.getWidth(Text.literal(title)) > titleSpace) {
            title = font.trimToWidth(title, titleSpace - 6) + "…";
        }
        int titleMiddle = (PADDING + BACK_WIDTH + toggleLeft) / 2;
        context.drawCenteredTextWithShadow(font, Text.literal(title), titleMiddle, 7, COLOR_TEXT);

        boolean enabled = selectedModule.isEnabled();
        boolean toggleHovered = inside(mouseX, mouseY, toggleLeft, 2, width - PADDING, HEADER_HEIGHT - 2);
        context.fill(toggleLeft, 2, width - PADDING, HEADER_HEIGHT - 2,
                enabled ? COLOR_BUTTON_ON : (toggleHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON));
        context.drawCenteredTextWithShadow(font, Text.literal(enabled ? "ON" : "OFF"),
                toggleLeft + TOGGLE_WIDTH / 2, 7, COLOR_TEXT);

        Text hint = Text.literal(listeningKeybind != null
                ? "Press a key to bind  ·  ESC cancels"
                : "Tap a row to change  ·  − / + adjust sliders");
        context.drawCenteredTextWithShadow(font, hint, width / 2, HEADER_HEIGHT + 3, COLOR_HINT);

        renderSettingsRows(context, mouseX, mouseY);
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
            int nameSpace = width - PADDING * 2 - ARROW_WIDTH - 46;
            if (font.getWidth(Text.literal(name)) > nameSpace) {
                name = font.trimToWidth(name, Math.max(8, nameSpace - 6)) + "…";
            }
            context.drawTextWithShadow(font, Text.literal(name), PADDING + 6, top + 5, COLOR_TEXT);

            String state = module.isEnabled() ? "ON" : "OFF";
            int stateWidth = font.getWidth(Text.literal(state));
            context.drawTextWithShadow(
                    font,
                    Text.literal(state),
                    width - PADDING - ARROW_WIDTH - 4 - stateWidth,
                    top + 5,
                    module.isEnabled() ? COLOR_ON : COLOR_OFF);

            int arrowLeft = width - PADDING - ARROW_WIDTH;
            boolean arrowHovered = inside(mouseX, mouseY, arrowLeft, top, width - PADDING, bottom);
            if (arrowHovered) {
                context.fill(arrowLeft, top, width - PADDING, bottom, COLOR_BUTTON_HOVER);
            }
            context.drawCenteredTextWithShadow(font, Text.literal("›"),
                    arrowLeft + ARROW_WIDTH / 2, top + 5, COLOR_MUTED);
        }
        renderScrollbar(context, modules.size());
    }

    private void renderSettingsRows(DrawContext context, int mouseX, int mouseY) {
        List<Setting> rows = settingsOf(selectedModule);
        boolean moduleKeyBindable = selectedModule.isKeybindable();
        int rowCount = rows.size() + (moduleKeyBindable ? 1 : 0);
        if (rowCount == 0) {
            context.drawCenteredTextWithShadow(
                    font,
                    Text.literal("This module has no settings"),
                    width / 2,
                    listTop + 6,
                    COLOR_MUTED);
            return;
        }
        if (moduleKeyBindable) {
            String value = selectedModule.getKey() == null ? "NONE" : selectedModule.getKey().displayLabel();
            if (listeningKeybind == selectedModule) {
                value = "…";
            }
            renderSettingRow(context, 0, "Keybind", value, COLOR_ROW, 6);
        }
        for (int index = 0; index < rows.size(); index++) {
            int rowIndex = index + (moduleKeyBindable ? 1 : 0);
            int rowY = listTop + rowIndex * ROW_HEIGHT - Math.round(scroll);
            int top = Math.max(rowY, listTop);
            int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
            if (bottom <= top) {
                continue;
            }
            Setting setting = rows.get(index);
            boolean hovered = hoveredRow(mouseX, mouseY, rowY);
            boolean active = highlighted(setting);
            int background = active ? COLOR_ROW_ENABLED : (hovered ? COLOR_ROW_HOVER : COLOR_ROW);
            int rightMargin;
            if (setting instanceof FloatSetting || setting instanceof IntSetting) {
                rightMargin = STEP_BUTTON * 2 + 10;
            } else if (setting instanceof ColorSetting) {
                rightMargin = 22;
            } else {
                rightMargin = 6;
            }
            renderSettingRow(context, rowIndex, String.valueOf(setting.getLabel()),
                    displayValue(setting), background, rightMargin);
            renderValueControls(context, mouseX, mouseY, top, bottom, setting);
            if (setting instanceof ColorSetting color) {
                int swatchLeft = width - PADDING - 16;
                context.fill(swatchLeft, top + 4, swatchLeft + 12, bottom - 4, color.getArgb());
                context.fill(swatchLeft, top + 4, swatchLeft + 12, top + 5, 0xFF000000);
            }
        }
        renderScrollbar(context, rowCount);
    }

    private void renderSettingRow(DrawContext context, int rowIndex,
                                   String label, String value, int background, int rightMargin) {
        int rowY = listTop + rowIndex * ROW_HEIGHT - Math.round(scroll);
        int top = Math.max(rowY, listTop);
        int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
        if (bottom <= top) {
            return;
        }
        context.fill(PADDING, top, width - PADDING, bottom, background);

        int valueLeft = width - PADDING - rightMargin;
        int labelSpace = Math.max(20, valueLeft - (PADDING + 6) - 8);
        if (font.getWidth(Text.literal(label)) > labelSpace) {
            label = font.trimToWidth(label, Math.max(8, labelSpace - 6)) + "…";
        }
        context.drawTextWithShadow(font, Text.literal(label), PADDING + 6, top + 5, COLOR_TEXT);

        int valueSpace = Math.max(20, valueLeft - (PADDING + 6) - 8);
        if (font.getWidth(Text.literal(value)) > valueSpace) {
            value = font.trimToWidth(value, Math.max(8, valueSpace - 6)) + "…";
        }
        context.drawTextWithShadow(font, Text.literal(value),
                Math.max(PADDING + 6, valueLeft - font.getWidth(Text.literal(value))), top + 5, COLOR_MUTED);
    }

    private void renderValueControls(DrawContext context, int mouseX, int mouseY,
                                      int top, int bottom, Setting setting) {
        if (!(setting instanceof FloatSetting) && !(setting instanceof IntSetting)) {
            return;
        }
        int plusLeft = width - PADDING - STEP_BUTTON;
        int minusLeft = plusLeft - STEP_BUTTON - 2;
        boolean plusHovered = inside(mouseX, mouseY, plusLeft, top, plusLeft + STEP_BUTTON, bottom);
        boolean minusHovered = inside(mouseX, mouseY, minusLeft, top, minusLeft + STEP_BUTTON, bottom);
        context.fill(minusLeft, top + 2, minusLeft + STEP_BUTTON, bottom - 2,
                minusHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.fill(plusLeft, top + 2, plusLeft + STEP_BUTTON, bottom - 2,
                plusHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.drawCenteredTextWithShadow(font, Text.literal("-"), minusLeft + STEP_BUTTON / 2, top + 5, COLOR_TEXT);
        context.drawCenteredTextWithShadow(font, Text.literal("+"), plusLeft + STEP_BUTTON / 2, top + 5, COLOR_TEXT);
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
        if (listeningKeybind != null && !(click.x() >= PADDING && click.x() < width - PADDING
                && click.y() >= HEADER_HEIGHT && click.y() < HEADER_HEIGHT + 16)) {
            listeningKeybind = null;
        }
        dragging = true;
        dragLastY = click.y();

        if (click.y() < HEADER_HEIGHT) {
            if (selectedModule != null) {
                if (click.x() < PADDING + BACK_WIDTH) {
                    selectedModule = null;
                    scroll = 0;
                } else if (click.x() >= width - PADDING - TOGGLE_WIDTH) {
                    selectedModule.toggle();
                    saveProfile();
                }
            }
            return true;
        }

        if (click.y() < listTop || click.y() >= listBottom) {
            return true;
        }

        if (selectedModule == null) {
            int index = (int) ((click.y() - listTop + scroll) / ROW_HEIGHT);
            List<Module> modules = modules();
            if (index < 0 || index >= modules.size()) {
                return true;
            }
            if (click.x() >= width - PADDING - ARROW_WIDTH) {
                selectedModule = modules.get(index);
                scroll = 0;
            } else {
                modules.get(index).toggle();
                saveProfile();
            }
            return true;
        }

        handleSettingClick(click);
        return true;
    }

    private void handleSettingClick(Click click) {
        int index = (int) ((click.y() - listTop + scroll) / ROW_HEIGHT);
        if (index < 0) {
            return;
        }
        if (selectedModule.isKeybindable()) {
            if (index == 0) {
                listeningKeybind = selectedModule;
                return;
            }
            index--;
        }
        List<Setting> rows = settingsOf(selectedModule);
        if (index < 0 || index >= rows.size()) {
            return;
        }
        Setting setting = rows.get(index);

        if (setting instanceof BooleanSetting toggle) {
            toggle.setValue(!toggle.getValue());
            saveProfile();
            return;
        }
        if (setting instanceof FloatSetting number) {
            if (click.x() >= width - PADDING - STEP_BUTTON) {
                number.increment();
            } else if (click.x() >= width - PADDING - STEP_BUTTON * 2 - 2) {
                number.decrement();
            } else {
                number.increment();
            }
            saveProfile();
            return;
        }
        if (setting instanceof IntSetting number) {
            int span = Math.max(1, number.getMaximum() - number.getMinimum());
            int step = span >= 200 ? 5 : (span >= 20 ? 2 : 1);
            if (click.x() >= width - PADDING - STEP_BUTTON) {
                number.setValue(number.getValue() + step);
            } else if (click.x() >= width - PADDING - STEP_BUTTON * 2 - 2) {
                number.setValue(number.getValue() - step);
            } else {
                number.setValue(number.getValue() + step);
            }
            saveProfile();
            return;
        }
        if (setting instanceof ChoiceSetting choice) {
            List<CharSequence> options = choice.getOptions();
            if (options == null || options.isEmpty()) {
                return;
            }
            boolean backwards = click.x() < PADDING + 52;
            int selected = 0;
            for (int candidate = 0; candidate < options.size(); candidate++) {
                if (choice.isSelected(options.get(candidate))) {
                    selected = candidate;
                    break;
                }
            }
            int next = (selected + (backwards ? -1 : 1) + options.size()) % options.size();
            choice.setValue(options.get(next));
            saveProfile();
            return;
        }
        if (setting instanceof KeybindSetting keybind) {
            keybind.setListeningForKey(true);
            listeningKeybind = keybind;
            return;
        }
        if (setting instanceof TextSetting text && text.isListMode() && !text.getEntries().isEmpty()) {
            text.removeEntry(text.getEntries().get(text.getEntries().size() - 1));
            saveProfile();
        }
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (listeningKeybind != null) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                if (listeningKeybind instanceof KeybindSetting keybind) {
                    keybind.setListeningForKey(false);
                }
            } else if (input.key() != GLFW.GLFW_KEY_UNKNOWN) {
                InputKey key = InputKey.fromCode(input.key());
                if (listeningKeybind instanceof KeybindSetting keybind) {
                    keybind.setKey(key);
                    keybind.setListeningForKey(false);
                } else if (listeningKeybind instanceof Module module) {
                    module.setKey(key);
                }
                saveProfile();
            }
            listeningKeybind = null;
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && selectedModule != null) {
            selectedModule = null;
            scroll = 0;
            return true;
        }
        return super.keyPressed(input);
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
        if (selectedModule == null) {
            int tabCount = ModuleCategory.values().length;
            tabsPerRow = Math.max(2, Math.min(tabCount, width / 90));
            int tabRows = (tabCount + tabsPerRow - 1) / tabsPerRow;
            listTop = HEADER_HEIGHT + tabRows * (TAB_HEIGHT + 2) + 14;
        } else {
            tabsPerRow = Math.max(2, Math.min(ModuleCategory.values().length, width / 90));
            listTop = HEADER_HEIGHT + 16;
        }
        listBottom = height - PADDING;
        listHeight = Math.max(ROW_HEIGHT, listBottom - listTop);
        clippingScroll();
    }

    private int tabWidth() {
        return Math.max(48, (width - PADDING * 2) / tabsPerRow);
    }

    private void clippingScroll() {
        int rowCount = selectedModule == null ? modules().size() : settingsRowCount();
        int maxScroll = Math.max(0, rowCount * ROW_HEIGHT - listHeight);
        if (scroll < 0) {
            scroll = 0;
        } else if (scroll > maxScroll) {
            scroll = maxScroll;
        }
    }

    private int settingsRowCount() {
        if (selectedModule == null) {
            return 0;
        }
        return settingsOf(selectedModule).size() + (selectedModule.isKeybindable() ? 1 : 0);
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

    private static List<Setting> settingsOf(Module module) {
        List<Setting> result = new ArrayList<>();
        if (module == null || module.settings == null) {
            return result;
        }
        for (Setting setting : module.settings) {
            if (setting != null && setting.isVisible()) {
                result.add(setting);
            }
        }
        return result;
    }

    private static void addShown(List<Module> target, Module module) {
        if (module != null && module.isVisible() && !(module instanceof ClickGui) && !target.contains(module)) {
            target.add(module);
        }
    }

    private static boolean highlighted(Setting setting) {
        if (setting instanceof BooleanSetting toggle) {
            return toggle.getValue();
        }
        if (setting instanceof ColorSetting color) {
            return color.getAlpha() != 0;
        }
        return false;
    }

    private static String displayValue(Setting setting) {
        if (setting instanceof BooleanSetting toggle) {
            return toggle.getValue() ? "ON" : "OFF";
        }
        if (setting instanceof FloatSetting number) {
            CharSequence override = number.getDisplayOverride();
            String text = override != null ? override.toString() : formatFloat(number.getValue());
            String unit = number.getUnitText();
            return unit == null || unit.isEmpty() ? text : text + " " + unit;
        }
        if (setting instanceof IntSetting number) {
            String unit = number.getUnitText();
            return unit == null || unit.isEmpty()
                    ? String.valueOf(number.getValue())
                    : number.getValue() + " " + unit;
        }
        if (setting instanceof ChoiceSetting choice) {
            return String.valueOf(choice.getValue());
        }
        if (setting instanceof KeybindSetting keybind) {
            if (keybind.isListeningForKey()) {
                return "…";
            }
            return keybind.getKey() == null ? "NONE" : keybind.getKey().displayLabel();
        }
        if (setting instanceof ColorSetting color) {
            return String.format("#%06X", color.getRgb());
        }
        if (setting instanceof TextSetting text) {
            if (text.isListMode()) {
                return text.getEntries().isEmpty() ? "empty" : text.getEntries().size() + " entries";
            }
            String value = text.getText();
            return value == null || value.isEmpty() ? String.valueOf(text.getPlaceholder()) : value;
        }
        return setting.getTypeId().isEmpty() ? "…" : setting.getTypeId();
    }

    private static String formatFloat(float value) {
        if (Math.abs(value - Math.round(value)) < 0.001F) {
            return String.valueOf(Math.round(value));
        }
        String text = String.format("%.2f", value);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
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
