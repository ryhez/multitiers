package com.multitiers.client.nametag;

import com.multitiers.client.AshfallApi;
import com.multitiers.client.compat.Compat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;

/**
 * Rewrites only player-name spans in server-created labels (Text Displays, holder entities).
 * The label is split into styled runs; text runs may be cut around a name, while anything else
 * (item sprites, keybinds, scores) is kept whole, so server icons in the label survive.
 */
public final class NametagTextDecorator {
    private NametagTextDecorator() {}

    /** A run of the label: splittable text, or a component kept whole ({@code atom}, one placeholder char). */
    private record Piece(String text, Style style, Component atom) {}

    /** Stands for an atom in the searchable text; never part of a name. */
    private static final String ATOM_PLACEHOLDER = "￼";

    // Labels are rebuilt at most every 250 ms instead of every frame (labels x players work).
    private static final FrameMemo<Component> MEMO = FrameMemo.byEquality(512);
    private static final FrameMemo<Component> LABEL_MEMO = FrameMemo.byEquality(512);

    private record LabelKey(int entityId, Component original) {}

    public static Component decorate(Component original) {
        if (original == null) return null;
        return MEMO.get(original, original, null, () -> compute(original));
    }

    /**
     * A server label (Text Display, or another entity's custom name): tiers go after the player
     * names it contains, else after the first line when it belongs to a player (see labelOwner).
     */
    public static Component decorateLabel(Entity label, Component original) {
        if (original == null) return null;
        // Named mobs and pets keep their names: only displays and invisible holder entities are labels.
        if (!(label instanceof net.minecraft.world.entity.Display) && !label.isInvisible()) return original;
        return LABEL_MEMO.get(new LabelKey(label.getId(), original), original, null, () -> {
            Component decorated = compute(original);
            if (decorated != original) return decorated;
            net.minecraft.world.entity.player.Player owner = labelOwner(label);
            // Only a label that stands in for the player's name gets the tiers: not when the player's own
            // nametag already shows them, and not on lines without a name (health "20 ❤", scores).
            if (owner == null || nameTagShown(owner) || !hasNameLikeWord(firstLine(original))) return original;
            return decorateAsPlayer(original, Compat.accountName(owner));
        });
    }

    /** Names that can appear in labels: players in the world and the TAB list, refreshed every 250 ms. */
    private static volatile String[] candidates = new String[0];
    private static volatile long candidatesAt;

    private static String[] candidates(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now - candidatesAt < 250) return candidates;
        String own = client.player.getName().getString();
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        for (AbstractClientPlayer player : client.level.players()) names.add(Compat.accountName(player));
        // Servers that draw their own nametags may hide or disguise the player entity: the TAB list
        // still has the account names.
        if (client.getConnection() != null) {
            for (var entry : client.getConnection().getOnlinePlayers()) {
                if (entry.getProfile() != null) names.add(Compat.profileName(entry.getProfile()));
            }
        }
        names.removeIf(name -> name == null || name.equalsIgnoreCase(own) || !AshfallApi.isValidNickname(name));
        String[] result = names.toArray(String[]::new);
        // Longest first, so "Steve_2" wins over "Steve" where both would match.
        java.util.Arrays.sort(result, Comparator.comparingInt(String::length).reversed());
        candidates = result;
        candidatesAt = now;
        return result;
    }

    private static Component compute(Component original) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return original;

        List<Piece> pieces = flatten(original);
        String full = text(pieces);
        // Small-caps letters fold to ASCII one char for one, so indices in `folded` match `full`.
        String folded = fold(full);

        List<Match> matches = new ArrayList<>();
        boolean[] occupied = null;
        for (String name : candidates(client)) {
            int from = 0;
            while (from <= folded.length() - name.length()) {
                int at = indexOfName(folded, name, from);
                if (at < 0) break;
                int end = at + name.length();
                if (occupied == null) occupied = new boolean[folded.length()];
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
            append(pieces, cursor, match.start(), rebuilt);
            MutableComponent namePart = Component.empty();
            append(pieces, match.start(), match.end(), namePart);
            rebuilt.append(TierNametagDecorator.decorateForTextDisplay(match.nickname(), namePart));
            cursor = match.end();
        }
        append(pieces, cursor, full.length(), rebuilt);
        return rebuilt;
    }

    /**
     * For a label that rides a known player but does not contain the account name (nick plugins,
     * custom fonts, ranks only): decorates the first non-blank line as that player's name.
     */
    public static Component decorateAsPlayer(Component original, String nickname) {
        if (original == null || !AshfallApi.isValidNickname(nickname)) return original;
        List<Piece> pieces = flatten(original);
        String full = text(pieces);
        int start = 0;
        while (start <= full.length()) {
            int end = full.indexOf('\n', start);
            if (end < 0) end = full.length();
            if (!full.substring(start, end).isBlank()) {
                MutableComponent line = Component.empty();
                append(pieces, start, end, line);
                Component decoratedLine = TierNametagDecorator.decorateForTextDisplay(nickname, line);
                if (decoratedLine == line) return original; // no tiers for this player
                MutableComponent rebuilt = Component.empty();
                append(pieces, 0, start, rebuilt);
                rebuilt.append(decoratedLine);
                append(pieces, end, full.length(), rebuilt);
                return rebuilt;
            }
            start = end + 1;
        }
        return original;
    }

    private record Match(int start, int end, String nickname) {}

    private static List<Piece> flatten(Component root) {
        List<Piece> out = new ArrayList<>();
        flatten(root, Style.EMPTY, out);
        return out;
    }

    private static void flatten(Component node, Style parent, List<Piece> out) {
        Style style = node.getStyle().applyTo(parent);
        ComponentContents contents = node.getContents();
        if (contents instanceof PlainTextContents plain) {
            if (!plain.text().isEmpty()) out.add(new Piece(plain.text(), style, null));
        } else if (contents instanceof TranslatableContents) {
            // Translations resolve to styled text runs (arguments keep their own styles).
            MutableComponent.create(contents).visit((partStyle, part) -> {
                if (!part.isEmpty()) out.add(new Piece(part, partStyle, null));
                return Optional.empty();
            }, style);
        } else {
            out.add(new Piece(ATOM_PLACEHOLDER, style, MutableComponent.create(contents).setStyle(style)));
        }
        for (Component sibling : node.getSiblings()) flatten(sibling, style, out);
    }

    private static String text(List<Piece> pieces) {
        StringBuilder text = new StringBuilder();
        for (Piece piece : pieces) text.append(piece.text());
        return text.toString();
    }

    /** Appends the characters [start, end) of the flattened label, cutting text runs where needed. */
    private static void append(List<Piece> pieces, int start, int end, MutableComponent destination) {
        if (start >= end) return;
        int offset = 0;
        for (Piece piece : pieces) {
            int length = piece.text().length();
            int from = Math.max(start, offset), to = Math.min(end, offset + length);
            if (from < to) {
                if (piece.atom() != null) destination.append(piece.atom());
                else destination.append(Component.literal(piece.text().substring(from - offset, to - offset)).setStyle(piece.style()));
            }
            offset += length;
            if (offset >= end) break;
        }
    }

    /**
     * The player a server label belongs to: the player it rides (directly or through a few
     * entities), else the player standing right under it. Plugins often teleport the label
     * every tick instead of seating it, so riding alone misses those servers.
     */
    public static net.minecraft.world.entity.player.Player labelOwner(Entity display) {
        Entity vehicle = display.getVehicle();
        for (int depth = 0; vehicle != null && depth < 4; depth++) {
            if (vehicle instanceof net.minecraft.world.entity.player.Player player) return player;
            vehicle = vehicle.getVehicle();
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return null;
        AbstractClientPlayer best = null;
        double bestDistance = 0.36; // within 0.6 blocks sideways
        for (AbstractClientPlayer player : client.level.players()) {
            double above = display.getY() - player.getY();
            // from the feet (labels lifted by a display transformation) to just over the head
            if (above < -0.5 || above > 3.0) continue;
            double dx = display.getX() - player.getX(), dz = display.getZ() - player.getZ();
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance) { bestDistance = distance; best = player; }
        }
        return best;
    }

    /** Whether the player's vanilla nametag is drawn (it already carries the tiers). */
    private static boolean nameTagShown(net.minecraft.world.entity.player.Player player) {
        if (player.isInvisible()) return false;
        net.minecraft.world.scores.Team team = player.getTeam();
        if (team == null) return true;
        Minecraft client = Minecraft.getInstance();
        boolean sameTeam = client.player != null && team.isAlliedTo(client.player.getTeam());
        return switch (team.getNameTagVisibility()) {
            case NEVER -> false;
            case HIDE_FOR_OTHER_TEAMS -> sameTeam;
            case HIDE_FOR_OWN_TEAM -> !sameTeam;
            default -> true;
        };
    }

    private static String firstLine(Component label) {
        for (String line : label.getString().split("\n")) if (!line.isBlank()) return line;
        return "";
    }

    /** A run of 3+ name characters with a letter in it, so "20 ❤" or "HP 20" is not a name. */
    private static boolean hasNameLikeWord(String text) {
        String folded = fold(text);
        int run = 0;
        boolean letter = false;
        for (int i = 0; i <= folded.length(); i++) {
            char c = i < folded.length() ? folded.charAt(i) : ' ';
            if (nameChar(c)) {
                run++;
                letter |= Character.isLetter(c);
            } else {
                if (run >= 3 && letter) return true;
                run = 0;
                letter = false;
            }
        }
        return false;
    }

    /** Wrapped lines of a decorated Text Display, kept while the decorated text and width stay the same. */
    private record Wrapped(Component decorated, int width, Object lines) {}
    private static final java.util.Map<Entity, Wrapped> WRAPPED = new java.util.WeakHashMap<>();

    /**
     * Line wrapping is the costly part of a Text Display: it is redone only when the decorated
     * text changes (at most every 250 ms, see LABEL_MEMO) instead of every frame.
     */
    @SuppressWarnings("unchecked")
    public static synchronized <T> T wrapCached(Entity display, Component decorated, int width,
                                                java.util.function.BiFunction<Component, Integer, T> split) {
        Wrapped wrapped = WRAPPED.get(display);
        // A rebuilt label is a new object every 250 ms but usually equal to the last one.
        if (wrapped == null || wrapped.width() != width
                || (wrapped.decorated() != decorated && !wrapped.decorated().equals(decorated))) {
            wrapped = new Wrapped(decorated, width, split.apply(decorated, width));
            WRAPPED.put(display, wrapped);
        }
        return (T) wrapped.lines();
    }

    /** Next case-insensitive occurrence of a whole name: no name character directly before or after it. */
    private static int indexOfName(String text, String needle, int from) {
        int last = text.length() - needle.length();
        for (int i = Math.max(0, from); i <= last; i++) {
            if (text.regionMatches(true, i, needle, 0, needle.length())
                    && (i == 0 || !nameChar(text.charAt(i - 1)))
                    && (i + needle.length() == text.length() || !nameChar(text.charAt(i + needle.length())))) return i;
        }
        return -1;
    }

    private static boolean nameChar(char c) {
        return c == '_' || (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /** Small-caps a..z; x has no small-caps form and stays as it is. */
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    /** Replaces small-caps letters (a common "font" in server nametags) with ASCII, keeping the length. */
    static String fold(String text) {
        char[] out = text.toCharArray();
        for (int i = 0; i < out.length; i++) {
            if (out[i] == 'x') continue;
            int letter = SMALL_CAPS.indexOf(out[i]);
            if (letter >= 0) out[i] = (char) ('a' + letter);
        }
        return new String(out);
    }
}
