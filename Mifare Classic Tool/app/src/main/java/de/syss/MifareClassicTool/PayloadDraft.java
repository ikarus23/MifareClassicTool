/*
 * Part of MIFARE Classic Tool (MCT). Licensed under the GNU General Public
 * License v3 (see LICENSE.txt in the repository root).
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package de.syss.MifareClassicTool;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Android-free helpers for the "Nutzdaten verwalten" workflow (copy, edit,
 * overwrite user data blocks). The dump format is the same as the one used
 * by {@link Common} and the {@link de.syss.MifareClassicTool.Activities.DumpEditor}:
 * a header line "+Sector: N" followed by 4 (sectors 0-31) or 16 (sectors 32+)
 * block lines of 32 hex characters each.
 */
public final class PayloadDraft {

    /** Marker for a block without data (same value as {@link MCReader#NO_DATA}). */
    public static final String NO_DATA = "--------------------------------";

    private static final String SECTOR_HEADER = "+Sector:";
    private static final int BLOCKS_SMALL_SECTOR = 4;
    private static final int BLOCKS_LARGE_SECTOR = 16;
    private static final int FIRST_LARGE_SECTOR = 32;

    private PayloadDraft() {
    }

    /** One block of user data. */
    public static final class Block {
        /** Sector index. */
        public final int sector;
        /** Block index inside the sector. */
        public final int block;
        /** 32 upper-case hex characters. */
        public final String data;

        public Block(int sector, int block, String data) {
            this.sector = sector;
            this.block = block;
            this.data = data;
        }
    }

    /**
     * @param sector Sector index.
     * @return Number of blocks in the sector (4 or 16).
     */
    public static int blocksInSector(int sector) {
        return sector < FIRST_LARGE_SECTOR ? BLOCKS_SMALL_SECTOR : BLOCKS_LARGE_SECTOR;
    }

    /**
     * A block may be used for copy and overwrite only if it is regular
     * application data: not the manufacturer block (sector 0, block 0)
     * and not a sector trailer (last block of a sector).
     * @param sector Sector index.
     * @param block Block index inside the sector.
     * @return True if the block is regular user data.
     */
    public static boolean isUserDataBlock(int sector, int block) {
        if (sector < 0 || block < 0) {
            return false;
        }
        int count = blocksInSector(sector);
        if (block >= count) {
            return false;
        }
        if (sector == 0 && block == 0) {
            // Manufacturer block (UID).
            return false;
        }
        // Sector trailer (keys and access conditions).
        return block != count - 1;
    }

    /**
     * @param data Block data.
     * @return True if the data consist of exactly 32 hex characters.
     */
    public static boolean isFullHexBlock(String data) {
        return data != null && data.matches("[0-9A-Fa-f]{32}");
    }

    /**
     * Normalise user input for one block: optional spaces are removed and
     * the result is upper-cased. Only exactly 16 bytes (32 hex characters)
     * are accepted.
     * @param input Text entered by the user.
     * @return The normalised 32-character hex string, or null if the input
     * is not a valid block.
     */
    public static String normalizeBlockInput(String input) {
        if (input == null) {
            return null;
        }
        String s = input.replaceAll("\\s", "");
        if (!isFullHexBlock(s)) {
            return null;
        }
        return s.toUpperCase(Locale.ROOT);
    }

    /**
     * Parse dump lines into sector -> block lines.
     * @param lines Lines of a dump file. May be null.
     * @return Sorted map sector -> block lines (each entry is 4 or 16 long),
     * or null if the lines are not a valid dump.
     */
    public static TreeMap<Integer, String[]> parseDump(String[] lines) {
        if (lines == null) {
            return null;
        }
        TreeMap<Integer, String[]> result = new TreeMap<>();
        Integer sector = null;
        List<String> blocks = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith(SECTOR_HEADER)) {
                if (sector != null && !storeSector(result, sector, blocks)) {
                    return null;
                }
                try {
                    sector = Integer.parseInt(
                            line.substring(SECTOR_HEADER.length()).trim());
                } catch (NumberFormatException e) {
                    return null;
                }
                blocks = new ArrayList<>();
            } else {
                if (sector == null || !line.matches("[0-9A-Fa-f-]{32}")) {
                    return null;
                }
                blocks.add(line.toUpperCase(Locale.ROOT));
            }
        }
        if (sector != null && !storeSector(result, sector, blocks)) {
            return null;
        }
        return result.isEmpty() ? null : result;
    }

    private static boolean storeSector(TreeMap<Integer, String[]> result,
            int sector, List<String> blocks) {
        if (sector < 0 || result.containsKey(sector)
                || blocks.size() != blocksInSector(sector)) {
            return false;
        }
        result.put(sector, blocks.toArray(new String[0]));
        return true;
    }

    /**
     * Serialise sectors into dump lines (inverse of {@link #parseDump(String[])}).
     * @param sectors Sector -> block lines.
     * @return Dump lines.
     */
    public static String[] toDumpLines(TreeMap<Integer, String[]> sectors) {
        List<String> lines = new ArrayList<>();
        for (TreeMap.Entry<Integer, String[]> e : sectors.entrySet()) {
            lines.add(SECTOR_HEADER + " " + e.getKey());
            for (String block : e.getValue()) {
                lines.add(block);
            }
        }
        return lines.toArray(new String[0]);
    }

    /**
     * Create an empty draft with the same sector layout as the given dump.
     * Every block is {@link #NO_DATA}.
     * @param layout Dump whose sectors are used.
     * @return Empty sector map.
     */
    public static TreeMap<Integer, String[]> emptyLike(TreeMap<Integer, String[]> layout) {
        TreeMap<Integer, String[]> empty = new TreeMap<>();
        for (Integer sector : layout.keySet()) {
            String[] blocks = new String[blocksInSector(sector)];
            for (int i = 0; i < blocks.length; i++) {
                blocks[i] = NO_DATA;
            }
            empty.put(sector, blocks);
        }
        return empty;
    }

    /**
     * All blocks of a dump that may be copied: regular user data blocks that
     * contain full data (no {@link #NO_DATA}).
     * @param dump Sector -> block lines.
     * @return Copyable blocks in sector/block order.
     */
    public static List<Block> copyableBlocks(TreeMap<Integer, String[]> dump) {
        List<Block> list = new ArrayList<>();
        for (TreeMap.Entry<Integer, String[]> e : dump.entrySet()) {
            String[] blocks = e.getValue();
            for (int b = 0; b < blocks.length; b++) {
                if (isUserDataBlock(e.getKey(), b) && isFullHexBlock(blocks[b])) {
                    list.add(new Block(e.getKey(), b, blocks[b]));
                }
            }
        }
        return list;
    }

    /**
     * Build a draft that contains only the selected blocks; all other blocks
     * are {@link #NO_DATA}.
     * @param layout Dump used for sector layout and block data.
     * @param selected Selected blocks, each as {@link #key(int, int)}.
     * @return Draft sector map.
     */
    public static TreeMap<Integer, String[]> draftFromSelection(
            TreeMap<Integer, String[]> layout, List<String> selected) {
        TreeMap<Integer, String[]> draft = emptyLike(layout);
        for (TreeMap.Entry<Integer, String[]> e : layout.entrySet()) {
            for (int b = 0; b < e.getValue().length; b++) {
                if (selected.contains(key(e.getKey(), b))) {
                    draft.get(e.getKey())[b] = e.getValue()[b];
                }
            }
        }
        return draft;
    }

    /**
     * Blocks that are part of a draft (non-empty, regular user data).
     * @param draft Draft sector map.
     * @return Draft blocks in sector/block order.
     */
    public static List<Block> draftBlocks(TreeMap<Integer, String[]> draft) {
        return copyableBlocks(draft);
    }

    /**
     * @param sector Sector index.
     * @param block Block index inside the sector.
     * @return Stable string key for a block, e.g. "3:1".
     */
    public static String key(int sector, int block) {
        return sector + ":" + block;
    }

    /**
     * @param current Data currently on the target tag.
     * @param next Data of the draft.
     * @return True if the block does not need to be written.
     */
    public static boolean isUnchanged(String current, String next) {
        return current != null && next != null
                && current.equalsIgnoreCase(next);
    }
}
