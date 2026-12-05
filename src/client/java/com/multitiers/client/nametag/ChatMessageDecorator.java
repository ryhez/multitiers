package com.multitiers.client.nametag;

import com.multitiers.client.MultiTiersConfig;
import java.util.ArrayList;
import java.util.List;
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
        String senderName = null;
        int start = Integer.MAX_VALUE;
        for (PlayerInfo entry : client.getConnection().getOnlinePlayers()) {
            if (entry == null || entry.getProfile() == null) continue;
            String candidate = com.multitiers.client.compat.Compat.profileName(entry.getProfile());
            if (candidate == null || candidate.isBlank()) continue;
            int at = indexOfIgnoreCase(plain, candidate);
            if (at >= 0 && at < start && isNameBoundary(plain, at - 1)
                    && isNameBoundary(plain, at + candidate.length())) {
                start = at;
                senderName = candidate;
            }
        }
        if (senderName == null || start == Integer.MAX_VALUE) return original;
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

    /** Runs once per TAB entry for each chat line: compares in place instead of lowercasing copies. */
    private static int indexOfIgnoreCase(String text, String needle) {
        int last = text.length() - needle.length();
        for (int i = 0; i <= last; i++) if (text.regionMatches(true, i, needle, 0, needle.length())) return i;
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
