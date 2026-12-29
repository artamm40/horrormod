package com.horrormod.item;

/** What the forester wrote down: the text of each page is in the language files. */
public final class ForestPages {
    public static final int COUNT = 14;

    public static String key(int page) {
        return "book.horrormod.notes." + page;
    }
}
