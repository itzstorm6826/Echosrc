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
import dev.dov.hack.echo.client.settings.RegistryListSetting;
import dev.dov.hack.echo.client.settings.Setting;
import dev.dov.hack.echo.client.settings.TextSetting;
import dev.dov.hack.echo.client.settings.list.RegistryEntryGroup;
import dev.dov.hack.echo.client.settings.list.SelectionState;
import java.util.ArrayList;
import java.util.Collections;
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
 * <p>Three views live here:
 * <ul>
 *   <li>the module list, split into category tabs;</li>
 *   <li>one module's settings, where toggles, sliders, dropdowns and keybinds
 *       can be edited with a tap;</li>
 *   <li>a whitelist picker for item and entity list settings, where whole
 *       groups (Swords, Axes, Food, Hostile, ...) can be switched on or off.</li>
 * </ul>
 */
public final class MobileDashboardScreen extends Screen {
    private static final String AUTOSAVE_PROFILE = "_autosave";
    private static final int ROW_HEIGHT = 22;
    private static final int TAB_HEIGHT = 22;
    private static final int TAB_GAP = 3;
    private static final int PANEL_LEFT = 6;
    private static final int PANEL_RIGHT = 6;
    private static final int HEADER_HEIGHT = 28;
    private static final int ARROW_WIDTH = 24;
    private static final int STEP_BUTTON = 22;
    private static final int BACK_WIDTH = 58;
    private static final int TOGGLE_WIDTH = 58;
    private static final int CLEAR_WIDTH = 52;
    private static final int TAB_MIN_WIDTH = 74;
    private static final int HINT_GAP = 16;

    private static final int COLOR_BACKDROP = 0xF2080910;
    private static final int COLOR_PANEL_TOP = 0xFF171B24;
    private static final int COLOR_PANEL_BOTTOM = 0xFF0B0D13;
    private static final int COLOR_HEADER_TOP = 0xFF232A39;
    private static final int COLOR_HEADER_BOTTOM = 0xFF151922;
    private static final int COLOR_ACCENT = 0xFF4C7DFF;
    private static final int COLOR_SEPARATOR = 0xFF242A36;
    private static final int COLOR_ROW = 0xFF151922;
    private static final int COLOR_ROW_ALT = 0xFF12151C;
    private static final int COLOR_ROW_ENABLED = 0xFF193A2C;
    private static final int COLOR_ROW_HOVER = 0xFF212734;
    private static final int COLOR_TAB = 0xFF1C212B;
    private static final int COLOR_TAB_HOVER = 0xFF2A3140;
    private static final int COLOR_BUTTON = 0xFF242A36;
    private static final int COLOR_BUTTON_HOVER = 0xFF343D4C;
    private static final int COLOR_BUTTON_ON = 0xFF2C8757;
    private static final int COLOR_TEXT = 0xFFF2F4F8;
    private static final int COLOR_MUTED = 0xFFA6ADBD;
    private static final int COLOR_ON = 0xFF6FE39C;
    private static final int COLOR_OFF = 0xFF8A92A2;
    private static final int COLOR_HINT = 0xFF7E8797;
    private static final int COLOR_PARTIAL = 0xFFFFC85C;
    private static final int COLOR_SCROLL_TRACK = 0xFF1B1F28;
    private static final int COLOR_SCROLL_THUMB = 0xFF3E4759;

    private ModuleCategory selectedCategory;
    private float scroll;
    private boolean dragging;
    private double dragLastY;

    /** Null while browsing the module list, set while editing one module. */
    private Module selectedModule;

    /** Set while choosing the entries of an item or entity list setting. */
    private RegistryListSetting<?> picker;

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
            layout();
            if (picker != null) {
                renderPicker(context, mouseX, mouseY);
            } else if (selectedModule != null) {
                renderSettings(context, mouseX, mouseY);
            } else {
                renderMenu(context, mouseX, mouseY);
            }
        } catch (Throwable brokenFrame) {
            EchoClient.LOGGER.error("Echo mobile menu failed to draw a frame", brokenFrame);
            close();
        }
    }

    // ------------------------------------------------------------------
    // Views
    // ------------------------------------------------------------------

    private void renderMenu(DrawContext context, int mouseX, int mouseY) {
        drawChrome(context);

        context.fill(PANEL_LEFT + 7, 7, PANEL_LEFT + 10, HEADER_HEIGHT - 7, COLOR_ACCENT);
        context.drawTextWithShadow(font, Text.literal("Echo"), PANEL_LEFT + 17, 10, COLOR_TEXT);
        String summary = menuSummary();
        context.drawTextWithShadow(font, Text.literal(summary),
                width - PANEL_RIGHT - 10 - font.getWidth(Text.literal(summary)), 10, COLOR_MUTED);

        renderTabs(context, mouseX, mouseY);

        Text hint = Text.literal("Tap to toggle  ·  tap › to open  ·  ESC closes");
        context.drawTextWithShadow(font, hint, PANEL_LEFT + 8, listTop - HINT_GAP, COLOR_HINT);

        renderRows(context, mouseX, mouseY);
    }

    private void renderSettings(DrawContext context, int mouseX, int mouseY) {
        drawChrome(context);

        boolean backHovered = inside(mouseX, mouseY, PANEL_LEFT + 4, 5, PANEL_LEFT + 4 + BACK_WIDTH, HEADER_HEIGHT - 5);
        context.fill(PANEL_LEFT + 4, 5, PANEL_LEFT + 4 + BACK_WIDTH, HEADER_HEIGHT - 5,
                backHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.drawCenteredTextWithShadow(font, Text.literal("< Back"),
                PANEL_LEFT + 4 + BACK_WIDTH / 2, 10, COLOR_TEXT);

        int toggleRight = width - PANEL_RIGHT - 4;
        int toggleLeft = toggleRight - TOGGLE_WIDTH;
        String title = String.valueOf(selectedModule.getName());
        int titleLeft = PANEL_LEFT + 4 + BACK_WIDTH + 8;
        int titleSpace = Math.max(40, toggleLeft - titleLeft - 12);
        if (font.getWidth(Text.literal(title)) > titleSpace) {
            title = font.trimToWidth(title, Math.max(8, titleSpace - 6)) + "…";
        }
        context.drawTextWithShadow(font, Text.literal(title), titleLeft, 10, COLOR_TEXT);

        boolean enabled = selectedModule.isEnabled();
        boolean toggleHovered = inside(mouseX, mouseY, toggleLeft, 5, toggleRight, HEADER_HEIGHT - 5);
        context.fill(toggleLeft, 5, toggleRight, HEADER_HEIGHT - 5,
                enabled ? COLOR_BUTTON_ON : (toggleHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON));
        context.drawCenteredTextWithShadow(font, Text.literal(enabled ? "ON" : "OFF"),
                toggleLeft + TOGGLE_WIDTH / 2, 10, COLOR_TEXT);

        Text hint = Text.literal(listeningKeybind != null
                ? "Press a key to bind  ·  ESC cancels"
                : "Tap a row to change  ·  - / + adjust");
        context.drawTextWithShadow(font, hint, PANEL_LEFT + 8, listTop - HINT_GAP, COLOR_HINT);

        renderSettingsRows(context, mouseX, mouseY);
    }

    private void renderPicker(DrawContext context, int mouseX, int mouseY) {
        drawChrome(context);

        boolean backHovered = inside(mouseX, mouseY, PANEL_LEFT + 4, 5, PANEL_LEFT + 4 + BACK_WIDTH, HEADER_HEIGHT - 5);
        context.fill(PANEL_LEFT + 4, 5, PANEL_LEFT + 4 + BACK_WIDTH, HEADER_HEIGHT - 5,
                backHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.drawCenteredTextWithShadow(font, Text.literal("< Back"),
                PANEL_LEFT + 4 + BACK_WIDTH / 2, 10, COLOR_TEXT);

        int clearRight = width - PANEL_RIGHT - 4;
        int clearLeft = clearRight - CLEAR_WIDTH;
        boolean clearHovered = inside(mouseX, mouseY, clearLeft, 5, clearRight, HEADER_HEIGHT - 5);
        context.fill(clearLeft, 5, clearRight, HEADER_HEIGHT - 5,
                clearHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.drawCenteredTextWithShadow(font, Text.literal("Clear"), clearLeft + CLEAR_WIDTH / 2, 10, COLOR_TEXT);

        String title = String.valueOf(picker.getLabel());
        int titleLeft = PANEL_LEFT + 4 + BACK_WIDTH + 8;
        int titleSpace = Math.max(30, clearLeft - titleLeft - 10);
        if (font.getWidth(Text.literal(title)) > titleSpace) {
            title = font.trimToWidth(title, Math.max(8, titleSpace - 6)) + "…";
        }
        context.drawTextWithShadow(font, Text.literal(title), titleLeft, 10, COLOR_TEXT);

        Text hint = Text.literal("Tap a group to allow or block every entry in it");
        context.drawTextWithShadow(font, hint, PANEL_LEFT + 8, listTop - HINT_GAP, COLOR_HINT);

        renderPickerRows(context, mouseX, mouseY, picker);
    }

    private <T> void renderPickerRows(DrawContext context, int mouseX, int mouseY,
                                      RegistryListSetting<T> setting) {
        List<RegistryEntryGroup<T>> groups = setting.getGroups();
        if (groups == null || groups.isEmpty()) {
            drawEmpty(context, "This list has no groups");
            return;
        }
        for (int index = 0; index < groups.size(); index++) {
            int rowY = rowTop(index);
            int top = Math.max(rowY, listTop);
            int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
            if (bottom <= top) {
                continue;
            }
            SelectionState state = setting.getGroupState(groups.get(index));
            boolean hovered = hoveredRow(mouseX, mouseY, rowY);
            int background = state == SelectionState.ALL
                    ? COLOR_ROW_ENABLED
                    : (hovered ? COLOR_ROW_HOVER : (index % 2 == 0 ? COLOR_ROW : COLOR_ROW_ALT));
            context.fill(PANEL_LEFT, top, width - PANEL_RIGHT, bottom, background);
            if (state != SelectionState.NONE) {
                context.fill(PANEL_LEFT, top, PANEL_LEFT + 3, bottom, state == SelectionState.ALL ? COLOR_ON : COLOR_PARTIAL);
            }

            String label = String.valueOf(groups.get(index).label());
            int rightMargin = 40;
            int labelSpace = Math.max(20, width - PANEL_RIGHT - rightMargin - (PANEL_LEFT + 10));
            if (font.getWidth(Text.literal(label)) > labelSpace) {
                label = font.trimToWidth(label, Math.max(8, labelSpace - 6)) + "…";
            }
            context.drawTextWithShadow(font, Text.literal(label), PANEL_LEFT + 10, top + 6, COLOR_TEXT);
            String value = switch (state) {
                case ALL -> "ON";
                case PARTIAL -> "PART";
                case NONE -> "OFF";
            };
            int color = switch (state) {
                case ALL -> COLOR_ON;
                case PARTIAL -> COLOR_PARTIAL;
                case NONE -> COLOR_OFF;
            };
            context.drawTextWithShadow(font, Text.literal(value),
                    width - PANEL_RIGHT - 8 - font.getWidth(Text.literal(value)), top + 6, color);
            context.drawHorizontalLine(PANEL_LEFT + 6, width - PANEL_RIGHT - 6, bottom, COLOR_SEPARATOR);
        }
        renderScrollbar(context, groups.size());
    }

    // ------------------------------------------------------------------
    // Module list
    // ------------------------------------------------------------------

    private void renderTabs(DrawContext context, int mouseX, int mouseY) {
        ModuleCategory[] categories = ModuleCategory.values();
        int tabWidth = tabWidth();
        for (int index = 0; index < categories.length; index++) {
            int row = index / tabsPerRow;
            int column = index % tabsPerRow;
            int x = PANEL_LEFT + column * tabWidth;
            int y = HEADER_HEIGHT + 4 + row * (TAB_HEIGHT + TAB_GAP);
            int right = Math.min(x + tabWidth - 2, width - PANEL_RIGHT - 4);
            if (right <= x) {
                continue;
            }
            boolean selected = categories[index] == selectedCategory;
            boolean hovered = inside(mouseX, mouseY, x, y, right + 2, y + TAB_HEIGHT);
            int accent = accentFor(categories[index]);
            context.fill(x, y, right + 2, y + TAB_HEIGHT, selected || hovered ? COLOR_TAB_HOVER : COLOR_TAB);
            if (selected) {
                context.fill(x, y, right + 2, y + TAB_HEIGHT, accent | 0x30000000);
                context.fill(x, y + TAB_HEIGHT - 3, right + 2, y + TAB_HEIGHT, accent);
            }
            String label = String.valueOf(categories[index].name);
            context.drawCenteredTextWithShadow(font, Text.literal(label),
                    x + (right + 2 - x) / 2, y + 7, selected ? COLOR_TEXT : COLOR_MUTED);
        }
    }

    private void renderRows(DrawContext context, int mouseX, int mouseY) {
        List<Module> modules = modules();
        if (modules.isEmpty()) {
            drawEmpty(context, "No modules in this category");
            return;
        }
        for (int index = 0; index < modules.size(); index++) {
            int rowY = rowTop(index);
            int top = Math.max(rowY, listTop);
            int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
            if (bottom <= top) {
                continue;
            }
            Module module = modules.get(index);
            boolean hovered = hoveredRow(mouseX, mouseY, rowY);
            int background = module.isEnabled()
                    ? COLOR_ROW_ENABLED
                    : (hovered ? COLOR_ROW_HOVER : (index % 2 == 0 ? COLOR_ROW : COLOR_ROW_ALT));
            context.fill(PANEL_LEFT, top, width - PANEL_RIGHT, bottom, background);
            if (module.isEnabled()) {
                context.fill(PANEL_LEFT, top, PANEL_LEFT + 3, bottom, accentFor(module.getCategory()));
            }

            String name = String.valueOf(module.getName());
            int nameSpace = width - PANEL_RIGHT - PANEL_LEFT - ARROW_WIDTH - 46;
            if (font.getWidth(Text.literal(name)) > nameSpace) {
                name = font.trimToWidth(name, Math.max(8, nameSpace - 6)) + "…";
            }
            context.drawTextWithShadow(font, Text.literal(name), PANEL_LEFT + 10, top + 6, COLOR_TEXT);

            String state = module.isEnabled() ? "ON" : "OFF";
            int stateWidth = font.getWidth(Text.literal(state));
            context.drawTextWithShadow(font, Text.literal(state),
                    width - PANEL_RIGHT - ARROW_WIDTH - 6 - stateWidth, top + 6,
                    module.isEnabled() ? COLOR_ON : COLOR_OFF);

            int arrowLeft = width - PANEL_RIGHT - ARROW_WIDTH;
            boolean arrowHovered = inside(mouseX, mouseY, arrowLeft, top, width - PANEL_RIGHT, bottom);
            if (arrowHovered) {
                context.fill(arrowLeft, top, width - PANEL_RIGHT, bottom, COLOR_BUTTON_HOVER);
            }
            context.drawCenteredTextWithShadow(font, Text.literal("›"),
                    arrowLeft + ARROW_WIDTH / 2, top + 6, arrowHovered ? COLOR_TEXT : COLOR_MUTED);
            context.drawHorizontalLine(PANEL_LEFT + 6, width - PANEL_RIGHT - 6, bottom, COLOR_SEPARATOR);
        }
        renderScrollbar(context, modules.size());
    }

    // ------------------------------------------------------------------
    // Settings list
    // ------------------------------------------------------------------

    private void renderSettingsRows(DrawContext context, int mouseX, int mouseY) {
        List<Setting> rows = settingsOf(selectedModule);
        boolean keybindable = selectedModule.isKeybindable();
        int rowCount = rows.size() + (keybindable ? 1 : 0);
        if (rowCount == 0) {
            drawEmpty(context, "This module has no settings");
            return;
        }
        if (keybindable) {
            String value = selectedModule.getKey() == null || selectedModule.getKey() == InputKey.NONE
                    ? "NONE"
                    : selectedModule.getKey().displayLabel();
            if (listeningKeybind == selectedModule) {
                value = "…";
            }
            renderSettingRow(context, mouseX, mouseY, 0, "Keybind", value, COLOR_ROW, ARROW_WIDTH + 4, false);
        }
        int offset = keybindable ? 1 : 0;
        for (int index = 0; index < rows.size(); index++) {
            int rowIndex = index + offset;
            Setting setting = rows.get(index);
            boolean hovered = hoveredRow(mouseX, mouseY, rowTop(rowIndex));
            boolean active = highlighted(setting);
            int background = active
                    ? COLOR_ROW_ENABLED
                    : (hovered ? COLOR_ROW_HOVER : (rowIndex % 2 == 0 ? COLOR_ROW : COLOR_ROW_ALT));
            int rightMargin;
            boolean arrow = false;
            if (setting instanceof FloatSetting || setting instanceof IntSetting) {
                rightMargin = STEP_BUTTON * 2 + 6;
            } else if (setting instanceof ColorSetting) {
                rightMargin = 24;
            } else if (setting instanceof RegistryListSetting<?>) {
                rightMargin = ARROW_WIDTH + 4;
                arrow = true;
            } else if (setting instanceof ChoiceSetting) {
                rightMargin = 18;
            } else {
                rightMargin = 8;
            }
            int rowY = rowTop(rowIndex);
            int top = Math.max(rowY, listTop);
            int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
            if (bottom <= top) {
                continue;
            }
            renderSettingRow(context, mouseX, mouseY, rowIndex,
                    String.valueOf(setting.getLabel()), displayValue(setting), background, rightMargin, arrow);
            renderValueControls(context, mouseX, mouseY, top, bottom, setting);
            if (setting instanceof ColorSetting color) {
                int swatchLeft = width - PANEL_RIGHT - 18;
                context.fill(swatchLeft, top + 5, swatchLeft + 14, bottom - 5, color.getArgb());
                context.drawVerticalLine(swatchLeft, top + 5, bottom - 5, 0xFF000000);
            }
            if (setting instanceof FloatSetting number) {
                drawProgressBar(context, bottom, fraction(number.getValue(), number.getMinimum(), number.getMaximum()));
            } else if (setting instanceof IntSetting number) {
                drawProgressBar(context, bottom, fraction(number.getValue(), number.getMinimum(), number.getMaximum()));
            }
            context.drawHorizontalLine(PANEL_LEFT + 6, width - PANEL_RIGHT - 6, bottom, COLOR_SEPARATOR);
        }
        renderScrollbar(context, rowCount);
    }

    private void renderSettingRow(DrawContext context, int mouseX, int mouseY, int rowIndex,
                                  String label, String value, int background,
                                  int rightMargin, boolean arrow) {
        int rowY = rowTop(rowIndex);
        int top = Math.max(rowY, listTop);
        int bottom = Math.min(rowY + ROW_HEIGHT - 2, listBottom);
        if (bottom <= top) {
            return;
        }
        context.fill(PANEL_LEFT, top, width - PANEL_RIGHT, bottom, background);

        int valueLeft = width - PANEL_RIGHT - rightMargin;
        int labelSpace = Math.max(20, valueLeft - (PANEL_LEFT + 10) - 8);
        if (font.getWidth(Text.literal(label)) > labelSpace) {
            label = font.trimToWidth(label, Math.max(8, labelSpace - 6)) + "…";
        }
        context.drawTextWithShadow(font, Text.literal(label), PANEL_LEFT + 10, top + 6, COLOR_TEXT);

        if (arrow) {
            int arrowLeft = width - PANEL_RIGHT - ARROW_WIDTH;
            boolean arrowHovered = inside(mouseX, mouseY, arrowLeft, top, width - PANEL_RIGHT, bottom);
            if (arrowHovered) {
                context.fill(arrowLeft, top, width - PANEL_RIGHT, bottom, COLOR_BUTTON_HOVER);
            }
            context.drawCenteredTextWithShadow(font, Text.literal("›"),
                    arrowLeft + ARROW_WIDTH / 2, top + 6, arrowHovered ? COLOR_TEXT : COLOR_MUTED);
            return;
        }

        int valueSpace = Math.max(20, valueLeft - (PANEL_LEFT + 10) - 8);
        if (font.getWidth(Text.literal(value)) > valueSpace) {
            value = font.trimToWidth(value, Math.max(8, valueSpace - 6)) + "…";
        }
        context.drawTextWithShadow(font, Text.literal(value),
                Math.max(PANEL_LEFT + 10, valueLeft - font.getWidth(Text.literal(value))),
                top + 6, COLOR_MUTED);
    }

    private void renderValueControls(DrawContext context, int mouseX, int mouseY,
                                     int top, int bottom, Setting setting) {
        if (!(setting instanceof FloatSetting) && !(setting instanceof IntSetting)) {
            return;
        }
        int plusLeft = width - PANEL_RIGHT - STEP_BUTTON;
        int minusLeft = plusLeft - STEP_BUTTON - 2;
        boolean plusHovered = inside(mouseX, mouseY, plusLeft, top, plusLeft + STEP_BUTTON, bottom);
        boolean minusHovered = inside(mouseX, mouseY, minusLeft, top, minusLeft + STEP_BUTTON, bottom);
        context.fill(minusLeft, top + 3, minusLeft + STEP_BUTTON, bottom - 3,
                minusHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.fill(plusLeft, top + 3, plusLeft + STEP_BUTTON, bottom - 3,
                plusHovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
        context.drawCenteredTextWithShadow(font, Text.literal("-"),
                minusLeft + STEP_BUTTON / 2, top + 6, COLOR_TEXT);
        context.drawCenteredTextWithShadow(font, Text.literal("+"),
                plusLeft + STEP_BUTTON / 2, top + 6, COLOR_TEXT);
    }

    // ------------------------------------------------------------------
    // Clicks
    // ------------------------------------------------------------------

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        if (click.button() != 0) {
            return super.mouseClicked(click, doubled);
        }
        if (listeningKeybind != null) {
            cancelKeyListening();
            return true;
        }

        if (click.y() < HEADER_HEIGHT) {
            if (picker != null) {
                if (click.x() < PANEL_LEFT + 4 + BACK_WIDTH) {
                    picker = null;
                    scroll = 0;
                } else if (click.x() >= width - PANEL_RIGHT - 4 - CLEAR_WIDTH) {
                    picker.replaceSelectedIds(Collections.emptySet());
                    saveProfile();
                }
            } else if (selectedModule != null) {
                if (click.x() < PANEL_LEFT + 4 + BACK_WIDTH) {
                    selectedModule = null;
                    scroll = 0;
                } else if (click.x() >= width - PANEL_RIGHT - 4 - TOGGLE_WIDTH) {
                    selectedModule.toggle();
                    saveProfile();
                }
            }
            return true;
        }

        if (picker == null && selectedModule == null) {
            int tabIndex = tabIndexAt(click.x(), click.y());
            if (tabIndex >= 0) {
                selectedCategory = ModuleCategory.values()[tabIndex];
                scroll = 0;
                return true;
            }
        }

        if (click.y() < listTop || click.y() >= listBottom) {
            return true;
        }
        dragging = true;
        dragLastY = click.y();

        int index = rowIndexAt(click.y());
        if (picker != null) {
            handlePickerClick(picker, index);
            return true;
        }
        if (selectedModule == null) {
            List<Module> modules = modules();
            if (index < 0 || index >= modules.size()) {
                return true;
            }
            if (click.x() >= width - PANEL_RIGHT - ARROW_WIDTH) {
                selectedModule = modules.get(index);
                scroll = 0;
            } else {
                modules.get(index).toggle();
                saveProfile();
            }
            return true;
        }
        handleSettingClick(click, index);
        return true;
    }

    private void handleSettingClick(Click click, int index) {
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
            if (click.x() >= width - PANEL_RIGHT - STEP_BUTTON) {
                number.increment();
            } else if (click.x() >= width - PANEL_RIGHT - STEP_BUTTON * 2 - 2) {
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
            if (click.x() >= width - PANEL_RIGHT - STEP_BUTTON) {
                number.setValue(number.getValue() + step);
            } else if (click.x() >= width - PANEL_RIGHT - STEP_BUTTON * 2 - 2) {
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
            boolean backwards = click.x() < PANEL_LEFT + 52;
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
        if (setting instanceof RegistryListSetting<?> list) {
            picker = list;
            scroll = 0;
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

    // ------------------------------------------------------------------
    // Keyboard and scrolling
    // ------------------------------------------------------------------

    @Override
    public boolean keyPressed(KeyInput input) {
        if (listeningKeybind != null) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                cancelKeyListening();
            } else if (input.key() != GLFW.GLFW_KEY_UNKNOWN) {
                InputKey key = InputKey.fromCode(input.key());
                if (listeningKeybind instanceof KeybindSetting keybind) {
                    keybind.setKey(key);
                    keybind.setListeningForKey(false);
                } else if (listeningKeybind instanceof Module module) {
                    module.setKey(key);
                }
                saveProfile();
                listeningKeybind = null;
            }
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (picker != null) {
                picker = null;
                scroll = 0;
                return true;
            }
            if (selectedModule != null) {
                selectedModule = null;
                scroll = 0;
                return true;
            }
        }
        return super.keyPressed(input);
    }

    private void cancelKeyListening() {
        if (listeningKeybind instanceof KeybindSetting keybind) {
            keybind.setListeningForKey(false);
        }
        listeningKeybind = null;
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
        cancelKeyListening();
        saveProfile();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ------------------------------------------------------------------
    // Painting helpers
    // ------------------------------------------------------------------

    private void drawChrome(DrawContext context) {
        context.fill(0, 0, width, height, COLOR_BACKDROP);
        context.fillGradient(PANEL_LEFT, 0, width - PANEL_RIGHT, height, COLOR_PANEL_TOP, COLOR_PANEL_BOTTOM);
        context.fillGradient(PANEL_LEFT, 0, width - PANEL_RIGHT, HEADER_HEIGHT,
                COLOR_HEADER_TOP, COLOR_HEADER_BOTTOM);
        context.fill(PANEL_LEFT, HEADER_HEIGHT - 2, width - PANEL_RIGHT, HEADER_HEIGHT, COLOR_ACCENT);
        context.drawVerticalLine(PANEL_LEFT, 0, height - 1, COLOR_SEPARATOR);
        context.drawVerticalLine(width - PANEL_RIGHT - 1, 0, height - 1, COLOR_SEPARATOR);
    }

    private void drawEmpty(DrawContext context, String message) {
        context.drawCenteredTextWithShadow(font, Text.literal(message),
                (PANEL_LEFT + width - PANEL_RIGHT) / 2, listTop + 8, COLOR_MUTED);
    }

    private void drawProgressBar(DrawContext context, int bottom, float fraction) {
        int left = PANEL_LEFT + 4;
        int right = width - PANEL_RIGHT - 4;
        if (right <= left) {
            return;
        }
        context.fill(left, bottom - 2, right, bottom - 1, COLOR_SEPARATOR);
        int filled = left + Math.round((right - left) * Math.max(0.0F, Math.min(1.0F, fraction)));
        if (filled > left) {
            context.fill(left, bottom - 2, filled, bottom - 1, COLOR_ACCENT);
        }
    }

    private void renderScrollbar(DrawContext context, int rowCount) {
        int contentHeight = rowCount * ROW_HEIGHT;
        if (contentHeight <= listHeight) {
            return;
        }
        int barHeight = Math.max(14, listHeight * listHeight / contentHeight);
        int maxScroll = contentHeight - listHeight;
        int barTop = listTop + (int) ((listHeight - barHeight) * (scroll / maxScroll));
        context.fill(width - PANEL_RIGHT - 3, listTop, width - PANEL_RIGHT - 1, listBottom, COLOR_SCROLL_TRACK);
        context.fill(width - PANEL_RIGHT - 3, barTop, width - PANEL_RIGHT - 1, barTop + barHeight, COLOR_SCROLL_THUMB);
    }

    private int rowTop(int index) {
        return listTop + index * ROW_HEIGHT - Math.round(scroll);
    }

    private int rowIndexAt(double y) {
        if (y < listTop || y >= listBottom) {
            return -1;
        }
        return (int) ((y - listTop + scroll) / ROW_HEIGHT);
    }

    private int tabIndexAt(double x, double y) {
        if (y < HEADER_HEIGHT || y >= listTop) {
            return -1;
        }
        int tabWidth = tabWidth();
        int column = (int) ((x - PANEL_LEFT) / tabWidth);
        int row = (int) ((y - HEADER_HEIGHT - 4) / (TAB_HEIGHT + TAB_GAP));
        if (column < 0 || column >= tabsPerRow || row < 0) {
            return -1;
        }
        int index = row * tabsPerRow + column;
        if (index < 0 || index >= ModuleCategory.values().length) {
            return -1;
        }
        int chipX = PANEL_LEFT + column * tabWidth;
        int chipTop = HEADER_HEIGHT + 4 + row * (TAB_HEIGHT + TAB_GAP);
        int chipRight = Math.min(chipX + tabWidth - 2, width - PANEL_RIGHT - 4);
        if (x >= chipRight + 2 || y >= chipTop + TAB_HEIGHT) {
            return -1;
        }
        return index;
    }

    private boolean hoveredRow(int mouseX, int mouseY, int rowY) {
        return mouseX >= PANEL_LEFT
                && mouseX < width - PANEL_RIGHT
                && mouseY >= Math.max(rowY, listTop)
                && mouseY < Math.min(rowY + ROW_HEIGHT - 2, listBottom);
    }

    private static boolean inside(int mouseX, int mouseY, int left, int top, int right, int bottom) {
        return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
    }

    private static int accentFor(ModuleCategory category) {
        return switch (category) {
            case COMBAT -> 0xFFFF6B6B;
            case MOVEMENT -> 0xFF57D9FF;
            case RENDER -> 0xFFB389FF;
            case WORLD -> 0xFF62D98B;
            case UTILITY -> 0xFFFFC85C;
            case INTERNALS -> 0xFF9AA4B8;
        };
    }

    private static float fraction(float value, float minimum, float maximum) {
        if (maximum <= minimum) {
            return 0.0F;
        }
        return (value - minimum) / (maximum - minimum);
    }

    private static float fraction(int value, int minimum, int maximum) {
        if (maximum <= minimum) {
            return 0.0F;
        }
        return (float) (value - minimum) / (float) (maximum - minimum);
    }

    // ------------------------------------------------------------------
    // Layout and data
    // ------------------------------------------------------------------

    private void layout() {
        int tabCount = ModuleCategory.values().length;
        int available = Math.max(1, width - PANEL_LEFT - PANEL_RIGHT);
        tabsPerRow = Math.max(2, Math.min(tabCount, available / TAB_MIN_WIDTH));
        if (selectedModule == null && picker == null) {
            int tabRows = (tabCount + tabsPerRow - 1) / tabsPerRow;
            listTop = HEADER_HEIGHT + 4 + tabRows * (TAB_HEIGHT + TAB_GAP) + HINT_GAP + 2;
        } else {
            listTop = HEADER_HEIGHT + HINT_GAP + 2;
        }
        listBottom = height - 4;
        listHeight = Math.max(ROW_HEIGHT, listBottom - listTop);
        clippingScroll();
    }

    private int tabWidth() {
        return Math.max(TAB_MIN_WIDTH, (width - PANEL_LEFT - PANEL_RIGHT) / tabsPerRow);
    }

    private void clippingScroll() {
        int rowCount = rowCount();
        int maxScroll = Math.max(0, rowCount * ROW_HEIGHT - listHeight);
        if (scroll < 0) {
            scroll = 0;
        } else if (scroll > maxScroll) {
            scroll = maxScroll;
        }
    }

    private int rowCount() {
        if (picker != null) {
            return pickerRowCount(picker);
        }
        if (selectedModule != null) {
            return settingsOf(selectedModule).size() + (selectedModule.isKeybindable() ? 1 : 0);
        }
        return modules().size();
    }

    private String menuSummary() {
        ModuleManager manager = EchoClient.ModuleManager;
        if (manager == null) {
            return "";
        }
        int enabled = 0;
        int total = 0;
        for (Module module : ModuleManager.allFeatures()) {
            if (module == null || !module.isVisible() || module instanceof ClickGui) {
                continue;
            }
            total++;
            if (module.isEnabled()) {
                enabled++;
            }
        }
        return enabled + " / " + total + " on";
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

    // ------------------------------------------------------------------
    // Whitelist helpers
    // ------------------------------------------------------------------

    private <T> void handlePickerClick(RegistryListSetting<T> setting, int index) {
        List<RegistryEntryGroup<T>> groups = setting.getGroups();
        if (groups == null || index < 0 || index >= groups.size()) {
            return;
        }
        RegistryEntryGroup<T> group = groups.get(index);
        if (group == null) {
            return;
        }
        SelectionState state = setting.getGroupState(group);
        setting.setGroupSelected(group, state != SelectionState.ALL);
        saveProfile();
    }

    private static <T> int pickerRowCount(RegistryListSetting<T> setting) {
        List<RegistryEntryGroup<T>> groups = setting == null ? null : setting.getGroups();
        return groups == null ? 0 : groups.size();
    }

    // ------------------------------------------------------------------
    // Values
    // ------------------------------------------------------------------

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
            return "‹ " + choice.getValue() + " ›";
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
        if (setting instanceof RegistryListSetting<?> list) {
            int selected = list.getSelectedCount();
            return selected == 0 ? "Any entry" : selected + " selected";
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

    private static void saveProfile() {
        if (EchoClient.ModuleConfig != null) {
            EchoClient.ModuleConfig.saveAsync(AUTOSAVE_PROFILE);
        }
    }
}
