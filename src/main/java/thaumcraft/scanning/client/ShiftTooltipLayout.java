package thaumcraft.scanning.client;

/** Geometry in scaled GUI pixels, independent of Minecraft's renderer. */
record ShiftTooltipLayout(int columns, int rows, int width, int height) {
    static final int ICON = 16;
    static final int STEP = 18;

    static ShiftTooltipLayout create(int count, int maxWidth) {
        int columns = Math.max(1, Math.min(count, Math.max(1, (maxWidth + STEP - ICON) / STEP)));
        int rows = (count + columns - 1) / columns;
        return new ShiftTooltipLayout(columns, rows, count == 0 ? 0 : (columns - 1) * STEP + ICON, rows * STEP);
    }
}
