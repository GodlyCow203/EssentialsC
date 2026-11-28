
package net.godlycow.org.essc.util;

import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;

public final class SmallCapsConverter {

    private SmallCapsConverter() {}

    public static String convert(String input) {
        if (input == null || input.isEmpty())
            return input;

        StringBuilder result = new StringBuilder(input.length());

        int i = 0;

        while (i < input.length()) {
            char c = input.charAt(i);

            //keep escaped characters as they are
            if (c == '\\' && i + 1 < input.length()) {
                result.append(c).append(input.charAt(i + 1));
                i += 2;
                continue;
            }

            //dont convert minimessage tags
            if (c == '<') {

                int end = findTagEnd(input, i);

                if (end != -1) {
                    result.append(convertTag(input.substring(i, end + 1)));
                    i = end + 1;

                    continue;
                }
            }

            //skip papi placeholders too
            if (c == '%') {
                int end = input.indexOf('%', i + 1);

                if (end != -1 && isPlaceholder(input, i + 1, end)) {
                    result.append(input, i, end + 1);
                    i = end + 1;

                    continue;
                }
            }

            if (c == '/' && isWordStart(input, i) && i + 1 < input.length() && Character.isLetter(input.charAt(i + 1))) {
                i = copyCommand(input, i, result);
                continue;
            }

            if (!Character.isWhitespace(c) && containsSlash(input, i)) {
                while (i < input.length() && !Character.isWhitespace(input.charAt(i))
                        && input.charAt(i) != '<') {
                    result.append(input.charAt(i++));
                }

                continue;
            }

            int index = "abcdefghijklmnopqrstuvwxyz".indexOf(c);
            result.append(index == -1 ? c : "ᴀʙᴄᴅᴇғɢʜɪᴊᴋʟᴍɴᴏᴘǫʀsᴛᴜᴠᴡxʏᴢ".charAt(index));

            i++;
        }

        return result.toString();
    }

    private static String convertTag(String   tag) {
        String content = tag.substring(1, tag.length() - 1);

        String hoverTag = "hover:show_text:";


        if (!content.regionMatches(true, 0, hoverTag, 0, hoverTag.length()))
            return tag;

        int start = hoverTag.length();

        if (start >= content.length())
            return tag;

        char quote = content.charAt(start);

        if ((quote != '\'' && quote  != '"')
                || content.charAt(content.length() - 1) != quote
                || content.length() - start < 2) {
            return tag;
        }

        String hoverText = content.substring(start + 1, content.length() - 1);

        return "<" + content.substring(0, start + 1) + convert(hoverText) + quote + ">";
    }


    private static int findTagEnd(String input ,  int start ) {
        int depth = 0;
        char quote = 0;

        for (int i = start; i < input.length(); i++) {
            char c = input.charAt(i);

            if (quote != 0) {
                if (c == '\\') {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }

                continue;
            }

            if ((c == '\'' || c == '"') && depth > 0) {
                quote = c;
            } else if (c == '<') {
                depth++;
            } else if (c == '>' && --depth == 0) {
                return i;
            }
        }

        return -1;
    }

    private static boolean isPlaceholder(String input, int start, int end) {
        if (start >= end)
            return false;

        for (int i = start; i < end; i++) {
            char c = input.charAt(i);

            if (!Character.isLetterOrDigit(c) && c != '_' && c != '-'
                    && c != '.' && c != ':') {
                return false;
            }
        }

        return true;
    }

    private static boolean isWordStart(String input, int index) {
        return index == 0 || Character.isWhitespace(input.charAt(index - 1)) || input.charAt(index - 1) == '>';
    }

    private static int copyCommand(String input, int i, StringBuilder result) {
        while (i < input.length() && input.charAt(i) != '\n') {
            if (input.charAt(i) == '<') {
                int end = findTagEnd(input, i);
                if (end == -1 || isStyleTag(input.substring(i + 1, end)))
                    return i;

                result.append(input, i, end + 1);
                i = end + 1;
                continue;
            }

            result.append(input.charAt(i++));
        }

        return i;
    }

    private static boolean isStyleTag(String content) {
        String name = content.startsWith("/") ? content.substring(1) : content;
        if (name.startsWith("#"))
            return true;

        int colon = name.indexOf(':');
        if (colon != -1)
            name = name.substring(0, colon);

        return StandardTags.defaults().has(name.toLowerCase(java.util.Locale.ROOT));
    }

    private static boolean containsSlash( String input, int start) {
        if (start > 0 && !Character.isWhitespace(input.charAt(start - 1))
                && input.charAt(start - 1) != '>') {
            return false;
        }

        for (int i = start; i < input.length(); i++) {
            char c = input.charAt(i);

            if (Character.isWhitespace(c) || c == '<')
                return false;
            if (c == '/')
                return true;
        }

        return false;
    }
}
