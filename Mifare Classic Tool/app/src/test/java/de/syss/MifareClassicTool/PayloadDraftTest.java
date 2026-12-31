/*
 * Part of MIFARE Classic Tool (MCT). Licensed under the GNU General Public
 * License v3 (see LICENSE.txt in the repository root).
 */
package de.syss.MifareClassicTool;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

import org.junit.Test;

public class PayloadDraftTest {

    private static final String DATA_A = "00112233445566778899AABBCCDDEEFF";
    private static final String DATA_B = "FFEEDDCCBBAA99887766554433221100";
    private static final String TRAILER = "A0A1A2A3A4A5FF078069FFFFFFFFFFFF";

    /** Minimal dump: sector 0 (4 blocks) and sector 1 (4 blocks). */
    private static String[] dump() {
        return new String[] {
            "+Sector: 0",
            "0102030405060708090A0B0C0D0E0F10",
            DATA_A,
            DATA_B,
            TRAILER,
            "+Sector: 1",
            "--------------------------------",
            DATA_B,
            "--------------------------------",
            TRAILER,
        };
    }

    @Test
    public void userDataRulesExcludeManufacturerAndTrailers() {
        assertFalse(PayloadDraft.isUserDataBlock(0, 0));
        assertTrue(PayloadDraft.isUserDataBlock(0, 1));
        assertTrue(PayloadDraft.isUserDataBlock(0, 2));
        assertFalse(PayloadDraft.isUserDataBlock(0, 3));
        assertFalse(PayloadDraft.isUserDataBlock(1, 3));
        assertFalse(PayloadDraft.isUserDataBlock(32, 15));
        assertTrue(PayloadDraft.isUserDataBlock(32, 14));
        assertFalse(PayloadDraft.isUserDataBlock(1, 4));
        assertFalse(PayloadDraft.isUserDataBlock(-1, 1));
    }

    @Test
    public void normalizeAcceptsOnly32HexCharacters() {
        assertEquals(DATA_A, PayloadDraft.normalizeBlockInput(
                "00 11 22 33 44 55 66 77 88 99 aa bb cc dd ee ff"));
        assertNull(PayloadDraft.normalizeBlockInput("0011"));
        assertNull(PayloadDraft.normalizeBlockInput(DATA_A + "00"));
        assertNull(PayloadDraft.normalizeBlockInput("ZZ112233445566778899AABBCCDDEEFF"));
        assertNull(PayloadDraft.normalizeBlockInput(null));
    }

    @Test
    public void parseAndSerialiseRoundTrip() {
        TreeMap<Integer, String[]> parsed = PayloadDraft.parseDump(dump());
        assertNotNull(parsed);
        assertEquals(2, parsed.size());
        assertArrayEquals(dump(), PayloadDraft.toDumpLines(parsed));
    }

    @Test
    public void parseRejectsInvalidDumps() {
        assertNull(PayloadDraft.parseDump(null));
        assertNull(PayloadDraft.parseDump(new String[] {DATA_A}));
        assertNull(PayloadDraft.parseDump(new String[] {"+Sector: 0", DATA_A}));
        assertNull(PayloadDraft.parseDump(new String[] {
            "+Sector: 0", DATA_A, DATA_A, DATA_A, "XYZ"}));
    }

    @Test
    public void copyableBlocksSkipProtectedAndEmptyBlocks() {
        List<PayloadDraft.Block> blocks =
                PayloadDraft.copyableBlocks(PayloadDraft.parseDump(dump()));
        assertEquals(3, blocks.size());
        assertEquals(PayloadDraft.key(0, 1), PayloadDraft.key(blocks.get(0).sector,
                blocks.get(0).block));
        assertEquals(PayloadDraft.key(0, 2), PayloadDraft.key(blocks.get(1).sector,
                blocks.get(1).block));
        assertEquals(PayloadDraft.key(1, 1), PayloadDraft.key(blocks.get(2).sector,
                blocks.get(2).block));
    }

    @Test
    public void draftContainsOnlySelectedBlocks() {
        TreeMap<Integer, String[]> source = PayloadDraft.parseDump(dump());
        TreeMap<Integer, String[]> draft = PayloadDraft.draftFromSelection(
                source, Arrays.asList(PayloadDraft.key(1, 1)));
        assertEquals(PayloadDraft.NO_DATA, draft.get(0)[1]);
        assertEquals(DATA_B, draft.get(1)[1]);
        assertEquals(1, PayloadDraft.draftBlocks(draft).size());
    }

    @Test
    public void unchangedDetectionIgnoresCase() {
        assertTrue(PayloadDraft.isUnchanged(DATA_A, DATA_A.toLowerCase()));
        assertFalse(PayloadDraft.isUnchanged(DATA_A, DATA_B));
        assertFalse(PayloadDraft.isUnchanged(null, DATA_B));
    }
}
