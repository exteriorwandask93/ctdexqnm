package furrynix.grenadehelper.ui;

/** Geometry in scaled GUI pixels; the smallest vanilla GUI is 320 by 240. */
record MainMenuLayout(Box navigation, Box updates, int rowHeight) {
    record Box(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }
    }

    static MainMenuLayout fit(int width, int height) {
        int margin = Math.clamp((width - 304) / 5, 10, 72);
        int column = Math.min(206, (width - margin * 2 - 10) / 2);
        int row = Math.clamp((height - 110) / 6, 19, 26);
        int h = 84 + 5 * row;
        int y = (height - h) / 2;
        return new MainMenuLayout(new Box(margin, y, column, h),
                new Box(width - margin - column, y + h - 108, column, 108), row);
    }

    Box row(int index) {
        return new Box(navigation.x + 10, navigation.y + 54 + (rowHeight + 5) * index,
                navigation.width - 20, rowHeight);
    }

    Box quit() {
        Box box = row(4);
        return new Box(box.x, box.y, box.width - 2 * (rowHeight + 5), rowHeight);
    }

    Box utility(int index) {
        Box box = row(4);
        return new Box(box.right() - rowHeight - index * (rowHeight + 5), box.y, rowHeight, rowHeight);
    }

    static Box updateAction(Box panel) {
        return new Box(panel.x + 10, panel.bottom() - 31, panel.width - 20, 21);
    }
}
