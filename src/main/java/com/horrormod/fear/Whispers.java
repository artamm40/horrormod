package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.command.HorrorCommands;
import com.horrormod.trap.Trap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * It reads what is said in the chat and now and then
 * leaves a sign nearby that answers. Twice a day at most.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID)
public class Whispers {
    private static final int PER_DAY = 2, GAP = 4800, KEPT = 4, LINE = 15;
    private static final Pattern CHOICE = Pattern.compile("(\\p{L}{3,}) (?:или|or) (\\p{L}{3,})");

    /** Keys (a word starting with one of these) and what it may write back. */
    private record Topic(String keys, String... replies) {
    }

    private static final Topic[] TOPICS = {
            new Topic("вендиг олен монстр чудовищ", "ты звал меня?", "я не чудовище", "говори тише. я рядом"),
            new Topic("страшн боюс боишь жутк", "правильно боишься", "бояться поздно", "я чую твой страх"),
            new Topic("спать спим сплю кроват поспи", "спи. я посижу рядом", "не закрывай глаза", "я подожду пока уснёшь"),
            new Topic("домой дом дома", "это уже не твой дом", "дверь не поможет", "я был у вас дома"),
            new Topic("шахт копать копаем пещер", "внизу темнее. иди", "я жду внизу", "не копай слишком глубоко"),
            new Topic("алмаз золот желез руд", "блестит. как твои глаза", "они тебе не пригодятся"),
            new Topic("еда есть голод кушать покуша жрать", "я тоже голоден", "что сегодня на ужин? ты?"),
            new Topic("морковк морковь картош пшениц посад ферм огород", "сажайте. урожай соберу я", "на этой земле растут кости"),
            new Topic("дерев лес руби дрова", "это мой лес", "деревья всё видят"),
            new Topic("строи построим стен забор", "стены меня не держат", "строй выше. я лезу"),
            new Topic("факел свет темно темнот ночь ночью", "свет когда-нибудь гаснет", "ночь длинная"),
            new Topic("пошли пойдем идем погнали", "я пойду с вами", "идите. я следом"),
            new Topic("где куда потерял", "сзади", "ближе чем ты думаешь"),
            new Topic("никого тихо спокойно безопасн", "ты уверен?", "тишина это я"),
            new Topic("убьем убить убей меч лук", "попробуй", "меч тебе не поможет"),
            new Topic("вода реку озер плыв", "в воде не отсидишься вечно", "выходи. я подожду"),
            new Topic("беги бежим убега валим", "бегите. так вкуснее"),
            new Topic("привет здаров здравству хай", "и тебе привет", "давно тебя жду"),
            new Topic("пока выхожу завтра", "не уходи", "завтра я приду раньше"),
            new Topic("люблю нравит лучший друг", "а меня любишь?", "я тоже хочу друга"),
            new Topic("кто ты это сделал табличк", "ты знаешь кто", "это не твой друг пишет"),
            new Topic("смотри видел слышал", "а я смотрю на тебя", "я тоже это слышал"),
    };

    private static final Topic[] ENGLISH = {
            new Topic("wendigo deer monster creature", "did you call me?", "i am no monster", "quieter. i am close"),
            new Topic("scared afraid fear creepy scary", "you should be", "too late to fear", "i smell your fear"),
            new Topic("sleep sleeping bed nap", "sleep. i will sit by you", "keep your eyes open", "i will wait"),
            new Topic("home house base", "it is not your home now", "the door will not help", "i was in your house"),
            new Topic("mine mining cave dig digging", "darker below. come", "i wait below", "do not dig too deep"),
            new Topic("diamond gold iron ore", "shiny. like your eyes", "you will not need them"),
            new Topic("food eat eating hungry dinner", "i am hungry too", "what is for dinner? you?"),
            new Topic("carrot potato wheat farm crops plant", "plant. i will harvest", "bones grow in this soil"),
            new Topic("tree forest wood chop logs", "this is my forest", "the trees see all"),
            new Topic("build building wall fence", "walls do not hold me", "build higher. i climb"),
            new Topic("torch light dark darkness night", "light goes out one day", "the night is long"),
            new Topic("lets come going follow", "i will come too", "go. i am behind you"),
            new Topic("where lost which", "behind", "closer than you think"),
            new Topic("nobody quiet calm safe", "are you sure?", "the quiet is me"),
            new Topic("kill sword bow fight", "try", "your sword will not help"),
            new Topic("water river lake swim", "you cannot stay wet forever", "come out. i will wait"),
            new Topic("run running flee escape", "run. you taste better"),
            new Topic("hello hey yo hiya", "hello to you", "i have waited for you"),
            new Topic("bye goodnight tomorrow quit", "do not go", "tomorrow i come earlier"),
            new Topic("love like friend best", "do you love me?", "i want a friend too"),
            new Topic("who sign signs", "you know who", "your friend did not write this"),
            new Topic("look see saw heard hear", "i am looking at you", "i heard it too"),
    };

    private record Pending(String text, long due) {
    }

    private record Choice(String a, String b, long until) {
    }

    private static final Map<UUID, Pending> pending = new HashMap<>();
    private static Choice asked;

    @SubscribeEvent
    public static void chat(ServerChatEvent event) {
        hear(event.getPlayer(), event.getRawText());
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Pending next = pending.get(player.getUUID());
            if (next != null && event.getServer().getTickCount() >= next.due()) {
                pending.remove(player.getUUID());
                write(player, next.text(), false);
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        pending.clear();
        asked = null;
    }

    private static boolean suits(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !Trap.inTrap(player)
                && player.level().dimension() == Level.OVERWORLD;
    }

    /** Decides whether what was said is worth answering. */
    private static void hear(ServerPlayer player, String said) {
        if (!suits(player) || said.startsWith("/")) return;
        ServerLevel level = player.serverLevel();
        Log log = log(level);
        if (log.today(level) >= PER_DAY || level.getGameTime() - log.at < GAP || !pending.isEmpty()) return;
        String reply = answer(said, player.getRandom(), false);
        if (reply == null) return;
        // not at once: a few seconds later, when the talk has moved on
        pending.put(player.getUUID(), new Pending(reply, level.getServer().getTickCount() + 60 + player.getRandom().nextInt(100)));
    }

    /** What it writes back, or null to keep silent. Sure = skip the dice (the test command). */
    private static String answer(String said, RandomSource random, boolean sure) {
        String text = said.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (text.isEmpty()) return null;
        Matcher choice = CHOICE.matcher(text);
        if (choice.find()) { // "this or that?": wait to hear which one is picked
            asked = new Choice(choice.group(1), choice.group(2), System.currentTimeMillis() + 40_000);
            return sure ? (russian(text) ? "а я бы выбрал " : "i would pick ") + asked.b() : null;
        }
        String[] words = text.split(" ");
        if (asked != null && System.currentTimeMillis() < asked.until()) {
            for (String word : words) {
                String other = same(word, asked.a()) ? asked.b() : same(word, asked.b()) ? asked.a() : null;
                if (other == null) continue;
                asked = null;
                if (!sure && random.nextInt(10) >= 7) return null;
                if (russian(other)) return random.nextBoolean() ? "я предпочитаю всё же " + other : "нет... лучше " + other;
                return random.nextBoolean() ? "i would still take " + other : "no... " + other + " is better";
            }
        }
        List<Topic> fit = new ArrayList<>();
        for (Topic topic : russian(text) ? TOPICS : ENGLISH) {
            if (mentions(words, topic.keys())) fit.add(topic);
        }
        if (!fit.isEmpty()) {
            if (!sure && random.nextInt(4) != 0) return null;
            String[] replies = fit.get(random.nextInt(fit.size())).replies();
            return replies[random.nextInt(replies.length)];
        }
        // nothing it knows about: once in a long while it just gives the words back
        if (words.length >= 2 && words.length <= 6 && (sure || random.nextInt(20) == 0)) {
            return "\"" + text + (russian(text) ? "\"... я слышал" : "\"... i heard");
        }
        return null;
    }

    private static boolean russian(String text) {
        return text.codePoints().anyMatch(c -> Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CYRILLIC);
    }

    private static boolean same(String word, String option) {
        int stem = Math.max(3, option.length() - 2);
        return word.length() >= stem && option.length() >= stem && word.startsWith(option.substring(0, stem));
    }

    private static boolean mentions(String[] words, String keys) {
        for (String key : keys.split(" ")) {
            for (String word : words) {
                // short keys must match exactly, or "дом" would catch "домино"
                if (key.length() <= 4 ? word.equals(key) : word.startsWith(key)) return true;
            }
        }
        return false;
    }

    /** The test command: answers this phrase right now, whatever the daily limit says. */
    public static boolean test(ServerPlayer player, String said) {
        String reply = answer(said, player.getRandom(), true);
        return reply != null && write(player, reply, true);
    }

    private static boolean write(ServerPlayer player, String text, boolean test) {
        ServerLevel level = player.serverLevel();
        if (!suits(player) || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return false;
        BlockPos at = spot(player);
        if (at == null) return false;
        Vec3 to = player.position().subtract(Vec3.atBottomCenterOf(at));
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)); // the writing faces the player
        level.setBlockAndUpdate(at, Blocks.SPRUCE_SIGN.defaultBlockState()
                .setValue(StandingSignBlock.ROTATION, RotationSegment.convertToSegment(yaw)));
        if (!(level.getBlockEntity(at) instanceof SignBlockEntity sign)) return false;
        List<String> lines = wrap(text);
        sign.updateText(front -> {
            SignText written = front;
            int first = lines.size() < 3 ? 1 : 0;
            for (int i = 0; i < lines.size() && first + i < 4; i++) {
                written = written.setMessage(first + i, Component.literal(lines.get(i)));
            }
            return written;
        }, true);
        sign.setWaxed(true);
        sign.getPersistentData().putBoolean("horrorWhisper", true);
        level.playSound(null, at, ModSounds.STEP.get(), SoundSource.HOSTILE, 0.7F, 0.7F);

        Log log = log(level);
        if (!test) {
            log.count = log.today(level) + 1;
            log.day = level.getDayTime() / 24000;
            log.at = level.getGameTime();
        }
        log.add(level, at);
        if (!test && player.getRandom().nextInt(4) == 0) HorrorCommands.watch(player); // and it is still there
        return true;
    }

    private static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > LINE) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word, 0, Math.min(word.length(), LINE));
        }
        lines.add(line.toString());
        return lines;
    }

    /** A free bit of ground a few steps from the player, behind their back if there is one. */
    private static BlockPos spot(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        for (int attempt = 0; attempt < 200; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2, far = 3 + random.nextDouble() * 5;
            if (attempt < 120 && look.x * Math.cos(angle) + look.z * Math.sin(angle) > 0.2) continue;
            BlockPos p = BlockPos.containing(player.getX() + Math.cos(angle) * far,
                    player.getY() + random.nextInt(5) - 2, player.getZ() + Math.sin(angle) * far);
            if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                    && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) return p;
        }
        return null;
    }

    // ---- kept with the world: how many today, and where they stand

    private static Log log(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Log::new, (tag, registries) -> Log.load(tag)), "horrormod_whispers");
    }

    private static final class Log extends SavedData {
        long day, at = -GAP;
        int count;
        long[] places = new long[0];

        static Log load(CompoundTag tag) {
            Log log = new Log();
            log.day = tag.getLong("day");
            log.at = tag.getLong("at");
            log.count = tag.getInt("count");
            log.places = tag.getLongArray("places");
            return log;
        }

        int today(ServerLevel level) {
            return day == level.getDayTime() / 24000 ? count : 0;
        }

        /** Remembers the new sign and takes the oldest ones down, so they do not pile up. */
        void add(ServerLevel level, BlockPos pos) {
            long[] all = java.util.Arrays.copyOf(places, places.length + 1);
            all[places.length] = pos.asLong();
            int extra = Math.max(0, all.length - KEPT);
            for (int i = 0; i < extra; i++) {
                BlockPos old = BlockPos.of(all[i]);
                if (level.isLoaded(old) && level.getBlockEntity(old) instanceof SignBlockEntity sign
                        && sign.getPersistentData().getBoolean("horrorWhisper")) level.removeBlock(old, false);
            }
            places = java.util.Arrays.copyOfRange(all, extra, all.length);
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            tag.putLong("day", day);
            tag.putLong("at", at);
            tag.putInt("count", count);
            tag.putLongArray("places", places);
            return tag;
        }
    }
}
