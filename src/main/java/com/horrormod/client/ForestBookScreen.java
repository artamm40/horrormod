package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.ForestPages;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's book, aged and grown over. One holds the forester's notes; the other one page per thing that can
 * be made: the picture of the crafting table, the items drawn on it, and what the thing is for.
 */
public class ForestBookScreen extends Screen {
    private static final ResourceLocation MOSS = art("book_moss");
    private static final int PAGE = 114;

    /** @param panel picture of the grid; @param live ingredients to draw on a blank one, by slot, or null */
    private record Craft(String title, String panel, ItemStack[] live, ItemStack result, String about) {
    }

    private final boolean craft;
    private final List<Craft> crafts;
    private int page;
    private PageButton forward, back;

    public ForestBookScreen(boolean craft) {
        super(Component.translatable(craft ? "item.horrormod.craft_book" : "item.horrormod.forest_notes"));
        this.craft = craft;
        this.crafts = craft ? crafts() : List.of();
    }

    public static void open(boolean craft) {
        Minecraft.getInstance().setScreen(new ForestBookScreen(craft));
    }

    private static ResourceLocation art(String name) {
        return ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "textures/gui/" + name + ".png");
    }

    private static ItemStack of(Item item) {
        return new ItemStack(item);
    }

    private static ItemStack[] grid(Object... placed) {
        ItemStack[] grid = new ItemStack[9];
        for (int i = 0; i < placed.length; i += 2) grid[(Integer) placed[i]] = of((Item) placed[i + 1]);
        return grid;
    }

    private static List<Craft> crafts() {
        List<Craft> list = new ArrayList<>();
        list.add(new Craft("craft.horrormod.flashlight.title", "blank", grid(1, Items.GLASS, 3, Items.IRON_INGOT, 4, Items.REDSTONE,
                5, Items.IRON_INGOT, 7, Items.IRON_INGOT), of(HorrorMod.FLASHLIGHT.get()),
                "craft.horrormod.flashlight.about"));
        list.add(new Craft("craft.horrormod.battery.title", "battery", null, new ItemStack(HorrorMod.BATTERY.get(), 2),
                "craft.horrormod.battery.about"));
        list.add(new Craft("craft.horrormod.salt.title", "blank", grid(0, Items.BONE_MEAL, 1, Items.BONE_MEAL, 3, Items.GRAVEL),
                new ItemStack(HorrorMod.SALT.get(), 2),
                "craft.horrormod.salt.about"));
        list.add(new Craft("craft.horrormod.amulet.title", "amulet", null, of(HorrorMod.AMULET.get()),
                "craft.horrormod.amulet.about"));
        list.add(new Craft("craft.horrormod.ward.title", "ward", null, of(HorrorMod.WARD_TOTEM_ITEM.get()),
                "craft.horrormod.ward.about"));
        list.add(new Craft("craft.horrormod.trap.title", "trap", null, of(HorrorMod.BEAR_TRAP_ITEM.get()),
                "craft.horrormod.trap.about"));
        list.add(new Craft("craft.horrormod.notes.title", "blank", grid(3, Items.BOOK, 4, Items.BONE),
                of(HorrorMod.FOREST_NOTES.get()), "craft.horrormod.notes.about"));
        list.add(new Craft("craft.horrormod.craftbook.title", "blank", grid(3, Items.BOOK, 4, Items.STRING),
                of(HorrorMod.CRAFT_BOOK.get()), "craft.horrormod.craftbook.about"));
        return list;
    }

    private int pages() {
        return craft ? crafts.size() : ForestPages.COUNT;
    }

    private int left() {
        return (width - 192) / 2;
    }

    @Override
    protected void init() {
        addRenderableWidget(net.minecraft.client.gui.components.Button
                .builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 100, 196, 200, 20).build());
        forward = addRenderableWidget(new PageButton(left() + 116, 159, true, b -> turn(1), true));
        back = addRenderableWidget(new PageButton(left() + 43, 159, false, b -> turn(-1), true));
        turn(0);
    }

    void turn(int by) {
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
        super.renderBackground(g, mouseX, mouseY, partial);
        int x = left();
        g.setColor(0.88F, 0.80F, 0.64F, 1);
        g.blit(BookViewScreen.BOOK_LOCATION, x, 2, 0, 0, 192, 192);
        g.setColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
        g.blit(MOSS, x, 2, 0, 0, 192, 192, 192, 192);
        String number = (page + 1) + " / " + pages();
        g.drawString(font, number, x + 148 - font.width(number), 18, 0x3A2A18, false);
        ItemStack hovered = null;
        if (craft) {
            hovered = craftPage(g, x, mouseX, mouseY);
        } else {
            text(g, ForestPages.key(page), x + 36, 32);
        }
        for (var child : children()) {
            if (child instanceof net.minecraft.client.gui.components.Renderable widget) widget.render(g, mouseX, mouseY, partial);
        }
        if (hovered != null) g.renderTooltip(font, hovered, mouseX, mouseY);
    }

    private void text(GuiGraphics g, String key, int x, int y) {
        for (var line : font.split(Component.translatable(key), PAGE)) {
            g.drawString(font, line, x, y, 0x000000, false);
            y += 9;
        }
    }

    private ItemStack craftPage(GuiGraphics g, int left, int mouseX, int mouseY) {
        Craft c = crafts.get(page);
        Component title = Component.translatable(c.title).withStyle(net.minecraft.ChatFormatting.BOLD);
        g.drawString(font, title, left + 93 - font.width(title) / 2, 31, 0x4A1810, false);
        int x = left + 35, y = 44;
        g.blit(art("craft/" + c.panel), x, y, 0, 0, 116, 54, 116, 54);
        ItemStack hovered = null;
        if (c.live != null) {
            for (int i = 0; i < 9; i++) {
                if (c.live[i] == null) continue;
                int ix = x + 1 + i % 3 * 18, iy = y + 1 + i / 3 * 18;
                g.renderItem(c.live[i], ix, iy);
                if (over(mouseX, mouseY, ix, iy)) hovered = c.live[i];
            }
        }
        g.renderItem(c.result, x + 95, y + 19);
        g.renderItemDecorations(font, c.result.getCount() > 1 ? c.result : ItemStack.EMPTY, x + 95, y + 19);
        if (over(mouseX, mouseY, x + 95, y + 19)) hovered = c.result;
        text(g, c.about, left + 36, 104);
        return hovered;
    }

    private static boolean over(int mouseX, int mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
    }
}
