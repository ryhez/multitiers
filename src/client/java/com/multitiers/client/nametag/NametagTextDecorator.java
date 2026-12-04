package com.multitiers.client.nametag;

import com.multitiers.client.nametag.TierNametagDecorator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Rewrites only player-name spans in server-created Text Display labels.
 * Text.visit supplies the original style for every text run, which is retained
 * when the component is rebuilt around the inserted tier fragments.
 */
public final class NametagTextDecorator {
    private NametagTextDecorator() {}

    private record StyledChar(char value, Style style) {}

    // Labels are rebuilt at most every 250 ms instead of every frame (labels x players work).
    private static final FrameMemo<Component> MEMO = FrameMemo.byEquality(512);

    public static Component decorate(Component original) {
        if (original == null) return null;
        return MEMO.get(original, original, null, () -> compute(original));
    }

    private static Component compute(Component original) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return original;

        List<String> names = new ArrayList<>();
        for (AbstractClientPlayer player : client.level.players()) {
            if (player == client.player) continue;
            String name = player.getName().getString();
            if (com.multitiers.client.AshfallApi.isValidNickname(name) && original.getString().toLowerCase(java.util.Locale.ROOT)
                    .contains(name.toLowerCase(java.util.Locale.ROOT))) {
                names.add(name);
            }
        }
        if (names.isEmpty()) return original;
        names.sort(Comparator.comparingInt(String::length).reversed());

        String full = original.getString();
        List<StyledChar> chars = new ArrayList<>(full.length());
        original.visit((style, part) -> {
            for (int i = 0; i < part.length(); i++) chars.add(new StyledChar(part.charAt(i), style));
            return Optional.empty();
        }, Style.EMPTY);
        if (chars.size() != full.length()) return original;

        List<Match> matches = new ArrayList<>();
        boolean[] occupied = new boolean[full.length()];
        for (String name : names) {
            int from = 0;
            while (from <= full.length() - name.length()) {
                int at = indexOfIgnoreCase(full, name, from);
                if (at < 0) break;
                int end = at + name.length();
                boolean overlaps = false;
                for (int i = at; i < end; i++) if (occupied[i]) { overlaps = true; break; }
                if (!overlaps) {
                    for (int i = at; i < end; i++) occupied[i] = true;
                    matches.add(new Match(at, end, name));
                }
                from = end;
            }
        }
        if (matches.isEmpty()) return original;
        matches.sort(Comparator.comparingInt(Match::start));

        MutableComponent rebuilt = Component.empty();
        int cursor = 0;
        for (Match match : matches) {
            appendStyled(chars, cursor, match.start(), rebuilt);
            MutableComponent namePart = Component.empty();
            appendStyled(chars, match.start(), match.end(), namePart);
            rebuilt.append(TierNametagDecorator.decorateForPlayer(match.nickname(), namePart));
            cursor = match.end();
        }
        appendStyled(chars, cursor, chars.size(), rebuilt);
        return rebuilt;
    }

    /**
     * For a label that rides a known player but does not contain the account name (nick plugins,
     * small-caps fonts, ranks only): decorates the first non-blank line as that player's name.
     */
    public static Component decorateAsPlayer(Component original, String nickname) {
        if (original == null || nickname == null) return original;
        String full = original.getString();
        List<StyledChar> chars = new ArrayList<>(full.length());
        original.visit((style, part) -> {
            for (int i = 0; i < part.length(); i++) chars.add(new StyledChar(part.charAt(i), style));
            return Optional.empty();
        }, Style.EMPTY);
        if (chars.size() != full.length() || full.isBlank()) return original;
        int start = 0;
        while (true) {
            int end = full.indexOf("\n", start);
            if (end < 0) end = full.length();
            if (!full.substring(start, end).isBlank()) {
                MutableComponent rebuilt = Component.empty();
                appendStyled(chars, 0, start, rebuilt);
                MutableComponent line = Component.empty();
                appendStyled(chars, start, end, line);
                rebuilt.append(TierNametagDecorator.decorateForPlayer(nickname, line));
                appendStyled(chars, end, chars.size(), rebuilt);
                return rebuilt;
            }
            if (end >= full.length()) return original;
            start = end + 1;
        }
    }

    private record Match(int start, int end, String nickname) {}

    private static int indexOfIgnoreCase(String text, String needle, int from) {
        int last = text.length() - needle.length();
        for (int i = Math.max(0, from); i <= last; i++) {
            if (text.regionMatches(true, i, needle, 0, needle.length())) return i;
        }
        return -1;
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
