package com.multitiers.client.nametag;

import com.multitiers.client.MultiTiersConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Inserts a tier badge next to the sender name in a formatted chat message. */
public final class ChatMessageDecorator {
    private ChatMessageDecorator() {}

    private record StyledChar(char value, Style style) {}

    /**
     * Rebuilds the currently rendered chat line from its styled ordered characters.
     * Decoration happens at render time, not when the message is first received. This
     * keeps the stored chat history untouched and makes Chat/Displayed tier toggles
     * apply immediately to both old and new messages.
     */
    // Visible chat lines are the same objects frame to frame: rebuild each at most every 250 ms.
    private static final FrameMemo<FormattedCharSequence> LINE_MEMO = FrameMemo.byIdentityWeak(512);

    public static FormattedCharSequence decorate(FormattedCharSequence original) {
        if (original == null) return null;
        return LINE_MEMO.get(original, original, null, () -> decorateLine(original));
    }

    private static FormattedCharSequence decorateLine(FormattedCharSequence original) {
        MutableComponent source = Component.empty();
        StringBuilder run = new StringBuilder();
        Style[] current = {null};
        original.accept((index, style, codePoint) -> {
            if (current[0] != null && !current[0].equals(style)) {
                source.append(Component.literal(run.toString()).setStyle(current[0]));
                run.setLength(0);
            }
            current[0] = style;
            run.appendCodePoint(codePoint);
            return true;
        });
        if (!run.isEmpty()) source.append(Component.literal(run.toString()).setStyle(current[0] == null ? Style.EMPTY : current[0]));
        Component decorated = decorate(source);
        return decorated == source ? original : decorated.getVisualOrderText();
    }

    public static Component decorate(Component original) {
        if (original == null) return original;
        MultiTiersConfig config = MultiTiersConfig.get();
        if (!config.tierTaggerEnabled || "off".equals(config.chatDisplay)) return original;
        Minecraft client = Minecraft.getInstance();
        if (client.getConnection() == null) return original;
        String plain = original.getString();
        Found sender = findFirst(plain, onlineNames(client));
        if (sender == null) return original;
        String senderName = sender.name();
        int start = sender.start();
        int end = start + senderName.length();

        List<StyledChar> chars = new ArrayList<>(plain.length());
        original.visit((style, part) -> {
            for (int i = 0; i < part.length(); i++) chars.add(new StyledChar(part.charAt(i), style));
            return Optional.empty();
        }, Style.EMPTY);
        if (chars.size() != plain.length()) return original;

        MutableComponent rebuilt = Component.empty();
        appendStyled(chars, 0, start, rebuilt);
        MutableComponent name = Component.empty();
        appendStyled(chars, start, end, name);
        rebuilt.append(TierNametagDecorator.decorateForChat(senderName, name));
        appendStyled(chars, end, chars.size(), rebuilt);
        return rebuilt;
    }

    /**
     * TAB names: {@code words} (lowercase to real name) are looked up word by word, so a chat line costs
     * the same with 5 or 500 players online. {@code others} have characters a word cannot contain
     * (".Steve" from Bedrock) and are searched for one by one.
     */
    record Names(Map<String, String> words, List<String> others) {
        static Names of(Iterable<String> names) {
            Names result = new Names(new HashMap<>(), new ArrayList<>());
            for (String name : names) {
                if (name == null || name.isBlank()) continue;
                boolean word = true;
                for (int i = 0; i < name.length() && word; i++) word = !isNameBoundary(name, i);
                if (word) result.words.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
                else result.others.add(name);
            }
            return result;
        }
    }

    record Found(int start, String name) {}

    private static Names names = Names.of(List.of());
    private static long namesAt;

    /** Collected once per 250 ms for all visible lines, not once per line. */
    private static Names onlineNames(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now - namesAt >= 250) {
            List<String> online = new ArrayList<>();
            for (PlayerInfo entry : client.getConnection().getOnlinePlayers()) {
                if (entry != null && entry.getProfile() != null)
                    online.add(com.multitiers.client.compat.Compat.profileName(entry.getProfile()));
            }
            names = Names.of(online);
            namesAt = now;
        }
        return names;
    }

    /** The name that appears first in the text as a whole word, or null. */
    static Found findFirst(String text, Names names) {
        Found first = null;
        for (int i = 0; i < text.length() && first == null; i++) {
            if (isNameBoundary(text, i)) continue;
            int start = i;
            while (!isNameBoundary(text, i)) i++;
            String name = names.words().get(text.substring(start, i).toLowerCase(Locale.ROOT));
            if (name != null) first = new Found(start, name);
        }
        for (String name : names.others()) {
            int at = indexOfName(text, name);
            if (at >= 0 && (first == null || at < first.start())) first = new Found(at, name);
        }
        return first;
    }

    /** The first whole-word occurrence, or -1; a name inside a longer word is skipped. */
    static int indexOfName(String text, String needle) {
        int last = text.length() - needle.length();
        for (int i = 0; i <= last; i++) {
            if (text.regionMatches(true, i, needle, 0, needle.length())
                    && isNameBoundary(text, i - 1) && isNameBoundary(text, i + needle.length())) return i;
        }
        return -1;
    }

    private static boolean isNameBoundary(String text, int index) {
        if (index < 0 || index >= text.length()) return true;
        char c = text.charAt(index);
        return !(Character.isLetterOrDigit(c) || c == '_');
    }

    private static void appendStyled(List<StyledChar> chars, int start, int end, MutableComponent destination) {
        if (start >= end) return;
        Style current = chars.get(start).style();
        StringBuilder chunk = new StringBuilder();
        for (int i = start; i < end; i++) {
            StyledChar ch = chars.get(i);
            if (!ch.style().equals(current)) {
                destination.append(Component.literal(chunk.toString()).setStyle(current));
                chunk.setLength(0);
                current = ch.style();
            }
            chunk.append(ch.value());
        }
        if (!chunk.isEmpty()) destination.append(Component.literal(chunk.toString()).setStyle(current));
    }
}
