package thaumcraft.scanning.client;
final class ShiftTooltipLayoutCheck {
    public static void main(String[] args) {
        expect(ShiftTooltipLayout.create(3, 300), 3, 1, 52, 18);
        expect(ShiftTooltipLayout.create(7, 61), 3, 3, 52, 54);
        expect(ShiftTooltipLayout.create(2, 1), 1, 2, 16, 36);
        expect(ShiftTooltipLayout.create(0, 250), 1, 0, 0, 0);
    }
    private static void expect(ShiftTooltipLayout got, int columns, int rows, int width, int height) {
        if (got.columns() != columns || got.rows() != rows || got.width()!=width || got.height()!=height)
            throw new AssertionError(got);
    }
}
