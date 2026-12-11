package org.crebs.coreui.menu;

import net.kyori.adventure.text.Component;
import org.crebs.coreui.menu.style.ThemeColour;
import org.crebs.coreui.menu.element.MenuElement;
import java.util.List;

public final class CoreMenu {
    private final String id;
    private final Component title;
    private final Component header;
    private final String defaultPage;
    private final ThemeColour theme;
    private final int width;
    private final int height;
    private final boolean rememberValues;
    private final List<MenuElement> elements;
    private final boolean background;
    private final boolean hoverFrame;
    private final boolean screenWarning;
    private final NativeControls nativeControls;

    CoreMenu(String id, Component title, Component header, String defaultPage, ThemeColour theme,
             int width, int height, boolean rememberValues, List<MenuElement> elements, boolean background, boolean hoverFrame,
             boolean screenWarning, NativeControls nativeControls) {
        this.nativeControls = nativeControls;
        this.background = background;
        this.hoverFrame = hoverFrame;
        this.screenWarning = screenWarning;
        this.id = id;
        this.title = title;
        this.header = header;
        this.defaultPage = defaultPage;
        this.theme = theme;
        this.width = width;
        this.height = height;
        this.rememberValues = rememberValues;
        this.elements = List.copyOf(elements);
    }

    public static CoreMenuBuilder builder(String id) {
        return new CoreMenuBuilder(id);
    }

    public String getId() {
        return id;
    }

    public Component getTitle() {
        return title;
    }

    public Component getHeader() { return header; }

    public boolean hasHeader() { return header != null; }

    public String getDefaultPage() {
        return defaultPage;
    }

    public ThemeColour getTheme() {
        return theme;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean remembersValues() {
        return rememberValues;
    }

    /** False when the menu turned off the shared hover frame around click areas (render/HoverFrame). */
    public boolean hasHoverFrame() {
        return hoverFrame;
    }

    /**
     * False when the menu never shows the "화면이 작아요" banner (render/MenuRenderer), e.g. a tall menu meant to be
     * scrolled in the dialog; otherwise the player's "GUI 비율 알림" setting decides.
     */
    public boolean showsScreenWarning() {
        return screenWarning;
    }

    /** False when the menu supplies its own background (e.g. image glyphs) instead of the theme panel. */
    public boolean hasBackground() {
        return background;
    }

    public List<MenuElement> getElements() {
        return elements;
    }

    /** Vanilla text fields and buttons under the canvas, or null (the usual: everything is drawn). */
    public NativeControls getNativeControls() {
        return nativeControls;
    }
}
