package com.horrormod.item;

import com.horrormod.HorrorMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** What everybody gets on entering the world: a flashlight, and once, the book about it. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Welcome {
    private static final String BOOK = "HorrorBook";

    private static final String[] PAGES = {
            "§4§lВЕНДИГО§r\n\nЗаписки лесника.\n\nЕсли ты это читаешь, значит, ты уже в его лесу.\n\nЧитай до конца.",
            "Он один. Других нет.\n\nРога, как сухие ветки, голый череп, рёбра наружу. Ходит на двух ногах, "
                    + "а крадётся на четырёх.\n\nОружие его не берёт.",
            "Сначала ты его почти не заметишь. Следы. Стук. Фигура вдали, которая рассыпается, если подойти.\n\n"
                    + "С каждой прожитой ночью он смелее.",
            "Ночь - его время. В темноте он приходит чаще.\n\nСвет помогает, но не спасает. Факелы он гасит, "
                    + "и они сами догорают.",
            "§lКОГДА ОН БЕЖИТ§r\n\nПрисел и зарычал - сейчас будет рывок или прыжок. Отскочи в сторону.\n\n"
                    + "Прыжок впечатает тебя в стену.",
            "Он лезет вверх, если ты строишься. Ползёт в щели, если ты в них прячешься.\n\nИ он запоминает, "
                    + "как ты уходил.",
            "Одного он боится: §9воды§r.\n\nЗайди в воду, и он уйдёт.\n\nНо не сиди там вечно.",
            "Он читает всё, что вы пишете друг другу.\n\nИногда отвечает табличкой.\n\nНе отвечай ему.",
            "§lФОНАРЬ§r\n\nСветит, пока в руке. Правая кнопка - выключить. Заряда на 8 минут; выключи, и он зарядится.\n\nВ шахтах есть узкие лазы: "
                    + "клавиша C, чтобы ползти.",
            "Последняя запись.\n\nЯ выключил фонарь, чтобы он меня не нашёл.\n\nОн и не искал.\n\n"
                    + "§4Он стоял рядом всё это время.§r"};

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        flashlight(player);
        CompoundTag root = player.getPersistentData();
        CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, kept);
        if (!kept.getBoolean(BOOK)) {
            kept.putBoolean(BOOK, true);
            give(player, book());
        }
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) flashlight(player);
    }

    private static void flashlight(ServerPlayer player) {
        boolean has = player.getInventory().contains(new ItemStack(HorrorMod.FLASHLIGHT.get()))
                || player.getOffhandItem().is(HorrorMod.FLASHLIGHT.get())
                || player.getInventory().items.stream().anyMatch(s -> s.is(HorrorMod.FLASHLIGHT.get()));
        if (!has) give(player, new ItemStack(HorrorMod.FLASHLIGHT.get()));
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static ItemStack book() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "Про Вендиго");
        tag.putString("author", "Лесник");
        ListTag pages = new ListTag();
        for (String page : PAGES) pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page))));
        tag.put("pages", pages);
        tag.putBoolean("resolved", true);
        return book;
    }
}
