package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.item.PageItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** The game's book, grown over and clawed: pages about the thing, then how to make what helps. */
public final class JournalScreen extends Screen {
    private static final ResourceLocation WEAR = ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, "textures/gui/journal.png");
    private static final int NOTES = 4;

    private record Craft(String key, ItemStack[] grid, ItemStack result) {}

    private final List<Craft> crafts;
    private int page;
    private ItemStack hovered;
    /** Torn pages this reader has glued in. */
    private final int torn;
    private PageButton forward, back;

    private JournalScreen(int torn) {
        super(Component.translatable("item.blinddweller.journal"));
        this.torn = torn;
        ItemStack none = ItemStack.EMPTY, iron = new ItemStack(Items.IRON_INGOT), copper = new ItemStack(Items.COPPER_INGOT);
        crafts = List.of(
                new Craft("locator", new ItemStack[]{none, iron, none, copper, new ItemStack(Items.REDSTONE), copper, none, iron, none},
                        new ItemStack(BlindDweller.LOCATOR.get())),
                new Craft("pebble", new ItemStack[]{none, none, none, none, new ItemStack(Items.COBBLESTONE), none, none, none, none},
                        new ItemStack(BlindDweller.PEBBLE.get(), 4)),
                new Craft("journal", new ItemStack[]{none, none, none, new ItemStack(Items.BOOK), new ItemStack(BlindDweller.PEBBLE.get()), none,
                        none, none, none}, new ItemStack(BlindDweller.JOURNAL.get())));
    }

    public static void open(int torn, boolean newest) {
        JournalScreen book = new JournalScreen(torn);
        if (newest) book.page = NOTES + torn - 1;
        Minecraft.getInstance().setScreen(book);
    }

    private int pages() {
        return NOTES + torn + (torn < PageItem.ALL ? 1 : 0) + crafts.size();
    }

    @Override
    protected void init() {
        int left = (width - 192) / 2;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 100, 196, 200, 20).build());
        forward = addRenderableWidget(new PageButton(left + 116, 159, true, b -> turn(1), true));
        back = addRenderableWidget(new PageButton(left + 43, 159, false, b -> turn(-1), true));
        turn(0);
    }

    public void turn(int by) {
        page = Math.max(0, Math.min(pages() - 1, page + by));
        if (forward != null) {
            forward.visible = page < pages() - 1;
            back.visible = page > 0;
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_PAGE_UP) turn(-1);
        else if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_DOWN) turn(1);
        else return super.keyPressed(key, scan, modifiers);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hovered = null;
        super.render(g, mouseX, mouseY, partial);
        if (hovered != null) g.renderTooltip(font, hovered, mouseX, mouseY);
    }

    /** The book is drawn as the screen's background: the buttons then lie on it, and nothing blurs it. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderTransparentBackground(g);
        int left = (width - 192) / 2;
        g.setColor(0.80F, 0.76F, 0.66F, 1);
        g.blit(BookViewScreen.BOOK_LOCATION, left, 2, 0, 0, 192, 192);
        g.setColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
        g.blit(WEAR, left, 2, 0, 0, 192, 192, 192, 192);
        String number = (page + 1) + " / " + pages();
        g.drawString(font, number, left + 148 - font.width(number), 18, 0x3A2A18, false);
        if (page < NOTES) text(g, Component.translatable("blinddweller.book." + page), left + 36, 32);
        else if (page < NOTES + torn) {
            int number_ = page - NOTES + 1;
            Component title = Component.translatable("blinddweller.page.title", number_).withStyle(ChatFormatting.BOLD);
            g.drawString(font, title, left + 93 - font.width(title) / 2, 31, 0x4A1810, false);
            text(g, Component.translatable("blinddweller.page." + number_), left + 36, 45);
        } else if (torn < PageItem.ALL && page == NOTES + torn) {
            text(g, Component.translatable("blinddweller.page.missing", PageItem.ALL - torn), left + 36, 45);
        } else hovered = craft(g, crafts.get(page - (pages() - crafts.size())), left, mouseX, mouseY);
    }

    private void text(GuiGraphics g, Component words, int x, int y) {
        for (var line : font.split(words, 116)) {
            g.drawString(font, line, x, y, 0x000000, false);
            y += 9;
        }
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF4A3C2C);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF9C8C70);
    }

    private ItemStack craft(GuiGraphics g, Craft c, int left, int mouseX, int mouseY) {
        Component title = c.result.getHoverName().copy().withStyle(ChatFormatting.BOLD);
        g.drawString(font, title, left + 93 - font.width(title) / 2, 31, 0x4A1810, false);
        int x = left + 36, y = 43;
        ItemStack hovered = null;
        for (int i = 0; i <= 9; i++) {
            int sx = i < 9 ? x + i % 3 * 18 : x + 94, sy = i < 9 ? y + i / 3 * 18 : y + 18;
            ItemStack item = i < 9 ? c.grid[i] : c.result;
            slot(g, sx, sy);
            if (item.isEmpty()) continue;
            g.renderItem(item, sx + 1, sy + 1);
            g.renderItemDecorations(font, item, sx + 1, sy + 1);
            if (mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18) hovered = item;
        }
        g.drawString(font, "→", x + 68, y + 23, 0x3A2A18, false);
        text(g, Component.translatable("blinddweller.book.craft." + c.key), left + 36, 103);
        return hovered;
    }
}
