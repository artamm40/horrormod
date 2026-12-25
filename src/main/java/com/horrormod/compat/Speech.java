package com.horrormod.compat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What a sentence means and which remembered phrase answers it. Plain Java, no game classes. */
public final class Speech {
    public enum Intent { HELLO, WHERE, COME, FOLLOW, STAY, GIVE, WHAT, DANGER, WHO, OTHER }

    /** A phrase of the real player: its words and what somebody else had just said before it. */
    public record Line(String text, String prompt) {
    }

    private Speech() {
    }

    private static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        for (String w : text.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е').split("[^\\p{L}\\p{N}]+")) {
            if (!w.isEmpty()) out.add(w);
        }
        return out;
    }

    /** Whole words; a trailing * means "starts with". */
    private static boolean has(List<String> words, String list) {
        for (String key : list.split(" ")) {
            for (String w : words) {
                if (key.endsWith("*") ? w.startsWith(key.substring(0, key.length() - 1)) : w.equals(key)) return true;
            }
        }
        return false;
    }

    public static Intent intent(String text) {
        List<String> w = words(text);
        if (has(w, "беги* бежим убега* олень оленя вендиго монстр* спасай* валим")) return Intent.DANGER;
        if (has(w, "дай дайте кинь скинь поделись подкинь")) return Intent.GIVE;
        if (has(w, "стой стоп подожди погоди жди постой")) return Intent.STAY;
        if (has(w, "пошли пойдем идем погнали го айда") || has(w, "за") && has(w, "мной")) return Intent.FOLLOW;
        if (has(w, "сюда подойди подбеги") || has(w, "ко") && has(w, "мне")) return Intent.COME;
        if (has(w, "где куда")) return Intent.WHERE;
        if (has(w, "настоящий двойник") || has(w, "кто это") && has(w, "ты")) return Intent.WHO;
        if (has(w, "что че чего шо") && has(w, "дела*")) return Intent.WHAT;
        if (has(w, "привет* здаров* здорово хай ку салют здравствуй*")) return Intent.HELLO;
        return Intent.OTHER;
    }

    /** Words that make a phrase a fitting answer. */
    private static String fitting(Intent intent) {
        return switch (intent) {
            case HELLO -> "привет* здаров* здорово хай ку салют";
            case WHERE -> "тут здесь дома внизу наверху около возле рядом иду";
            case COME, FOLLOW -> "иду щас сейчас ща ок окей ладно давай пошли бегу";
            case STAY -> "жду стою ок окей ладно хорошо давай";
            case GIVE -> "держи на щас сейчас лови ща бери";
            case WHAT -> "дела* рублю копаю строю ищу смотрю собираю иду";
            case DANGER -> "бежим беги блин ой где что серьезно";
            case WHO -> "да я конечно че чего";
            case OTHER -> "";
        };
    }

    private static Set<String> stems(String text) {
        Set<String> out = new HashSet<>();
        for (String w : words(text)) if (w.length() > 1) out.add(w.length() > 4 ? w.substring(0, 4) : w);
        return out;
    }

    static double likeness(String a, String b) {
        Set<String> x = stems(a), y = stems(b);
        if (x.isEmpty() || y.isEmpty()) return 0;
        Set<String> both = new HashSet<>(x);
        both.retainAll(y);
        return (double) both.size() / (x.size() + y.size() - both.size());
    }

    /**
     * The index of the line that best answers what was heard, or -1 to say nothing.
     * Skipped indexes (said a moment ago) are never chosen. Later lines win a tie: they are fresher.
     */
    public static int answer(String heard, List<Line> lines, Set<Integer> skip) {
        Intent intent = intent(heard);
        int best = -1;
        double top = 0;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (skip.contains(i) || line.text().isEmpty()) continue;
            double score = 0;
            double asked = likeness(heard, line.prompt()); // the real one answered this before
            if (asked >= 0.3) score += 3 + asked * 3;
            if (intent != Intent.OTHER && has(words(line.text()), fitting(intent))) score += 2;
            double topic = likeness(heard, line.text());
            if (topic >= 0.2 && topic < 0.8) score += 1 + topic; // same subject, but not a mere echo
            if (score > 0 && score >= top) {
                top = score;
                best = i;
            }
        }
        return best;
    }

    /** A line to say of its own accord that has to do with what it is busy with. */
    public static int remark(String topic, List<Line> lines, Set<Integer> skip) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (!skip.contains(i) && has(words(lines.get(i).text()), topic)) return i;
        }
        return -1;
    }
}
