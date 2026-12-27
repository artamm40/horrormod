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

/** What everybody gets the first time they enter the world: a flashlight and the book. Never again. */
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
            "§lКРАФТ§r\n\nФонарик: стекло сверху, под ним редстоун, по бокам и снизу железо (3 шт).\n\n"
                    + "Батарейки (2 шт): столбиком самородок железа, редстоун, медный слиток.",
            "§lФОНАРЬ§r\n\nСветит, пока в руке. Правая кнопка - выключить.\n\nРаботает на батарейках: Shift+ПКМ по фонарику в инвентаре.\n\nВ шахтах есть узкие лазы: "
                    + "клавиша C, чтобы ползти.",
            "§lЗАЩИТА§r\n\n§8Соль§r: 2 костной муки + гравий. Замкни круг - он не переступит. "
                    + "Но каждый натиск разносит соль, а дождь её смывает.",
            "§8Обережный столб§r: костный блок, под ним бревно и ещё бревно, по бокам кости.\n\n"
                    + "Корми солью: 1 щепоть - 1 минута, до пяти.",
            "§8Костяной оберег§r: нить, 3 кости и золотой слиток. Держи в левой руке: примет один удар и рассыпется.\n\n"
                    + "§8Капкан§r: 5 железа и нажимная плита.",
            "Последняя запись.\n\nЯ выключил фонарь, чтобы он меня не нашёл.\n\nОн и не искал.\n\n"
                    + "§4Он стоял рядом всё это время.§r"};

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag root = player.getPersistentData();
        CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, kept);
        if (!kept.getBoolean(BOOK)) {
            kept.putBoolean(BOOK, true);
            give(player, new ItemStack(HorrorMod.FLASHLIGHT.get()));
            give(player, book());
        }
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
